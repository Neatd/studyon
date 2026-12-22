// k6 처리 한계 측정: user-journey.js 와 같은 학습자 흐름을, 동시 사용자를 계단식으로 올리며 돌린다.
//
//  - 단계마다 30초 동안 올리고 90초 유지. 유지 구간에서만 단계별 지표를 모은다 (step 태그)
//  - 로그인은 2년 치 기록이 있는 회원(veteran-*)으로 → 누적 계산(내 레벨·배지·분석)이 가장 무거운 경우
//    서버는 SPRING_PROFILES_ACTIVE=…,loadtest LOADTEST_VETERANS=<최대 VU> 로 띄운다
//  - 서버 상태(CPU·DB 커넥션 대기·힙·GC)도 VU 1~2번이 /actuator/prometheus 를 읽어 같은 단계로 기록한다
//  - 처리 한계 = 실패율 1% 미만, 읽기 p95 300ms, 쓰기 p95 500ms 를 모두 지킨 마지막 단계
//
// 실행: k6 run -e BASE_URL=http://localhost:8080 -e STEPS=100,200,300 docs/loadtest/capacity.js
import http from 'k6/http'
import exec from 'k6/execution'
import { Trend } from 'k6/metrics'
import { journey } from './user-journey.js'

const BASE = __ENV.BASE_URL || 'http://localhost:8080'
const STEPS = (__ENV.STEPS || '100,200,300,400,600,800').split(',').map(Number)
const RAMP_S = 30
const HOLD_S = 90
const LIMITS = { fail: 0.01, read: 300, write: 500 }
// 어느 화면이 먼저 느려지는지 보려고 엔드포인트별 p95 도 단계마다 모은다 (user-journey.js 의 name 태그)
const ENDPOINTS = ['game_me', 'analytics', 'league', 'summary', 'goal_status', 'card_stats', 'my_studies', 'unread', 'ranking', 'record']

const serverCpu = new Trend('server_cpu_percent')
const systemCpu = new Trend('system_cpu_percent')
const dbPending = new Trend('db_pending')
const dbActive = new Trend('db_active')
const heapMb = new Trend('heap_used_mb')
const gcMsPerSec = new Trend('gc_ms_per_sec')

const stages = STEPS.flatMap((target) => [
  { duration: `${RAMP_S}s`, target },
  { duration: `${HOLD_S}s`, target },
])
stages.push({ duration: '20s', target: 0 })

// k6 는 기준(threshold)이 걸린 태그 조합만 따로 집계하므로, 단계마다 넉넉한 기준을 걸어 값을 받는다
const loose = (metric) => (metric === 'http_req_failed' ? ['rate<=1'] : metric === 'http_reqs' ? ['count>=0'] : ['max>=0'])
const perStep = {}
STEPS.forEach((_, i) => {
  const s = `step:${i + 1}`
  perStep[`http_req_duration{${s},kind:read}`] = loose()
  perStep[`http_req_duration{${s},kind:write}`] = loose()
  perStep[`http_req_failed{${s}}`] = loose('http_req_failed')
  perStep[`http_reqs{${s}}`] = loose('http_reqs')
  for (const name of ENDPOINTS) perStep[`http_req_duration{${s},name:${name}}`] = loose()
  for (const m of ['server_cpu_percent', 'system_cpu_percent', 'db_pending', 'db_active', 'heap_used_mb', 'gc_ms_per_sec']) {
    perStep[`${m}{${s}}`] = loose()
  }
})

export const options = {
  setupTimeout: '10m',
  scenarios: {
    capacity: { executor: 'ramping-vus', startVUs: 0, stages, gracefulRampDown: '10s' },
  },
  thresholds: perStep,
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
}

const json = { 'Content-Type': 'application/json' }

export function setup() {
  const users = Math.max(...STEPS)
  const tokens = []
  for (let i = 0; i < users; i++) {
    const res = http.post(`${BASE}/api/auth/login`, JSON.stringify({ email: `veteran-${i}@load.studyon.dev`, password: 'password1234' }),
      { headers: json, tags: { name: 'login' } })
    if (res.status === 200) tokens.push(res.json('accessToken'))
  }
  if (tokens.length < users) throw new Error(`veteran 계정 로그인 ${tokens.length}/${users}. LOADTEST_VETERANS 를 최대 VU 이상으로 띄웠는지 확인하세요.`)
  return { tokens }
}

/** 지금이 몇 번째 단계의 유지 구간인지 (올리는 중이면 null) */
function currentStep() {
  const elapsed = (Date.now() - exec.scenario.startTime) / 1000
  const i = Math.floor(elapsed / (RAMP_S + HOLD_S))
  if (i >= STEPS.length) return null
  return elapsed - i * (RAMP_S + HOLD_S) >= RAMP_S ? i + 1 : null
}

let lastGc = null

function probe(step) {
  const res = http.get(`${BASE}/actuator/prometheus`, { tags: { name: 'probe' }, responseType: 'text' })
  if (res.status !== 200 || !res.body) return
  const text = String(res.body)
  const sum = (re) => {
    let total = 0
    let found = false
    re.lastIndex = 0
    for (let m = re.exec(text); m !== null; m = re.exec(text)) {
      total += Number(m[1])
      found = true
    }
    return found ? total : null
  }
  const tags = { step: String(step) }
  const cpu = sum(/^process_cpu_usage(?:\{[^}]*\})? ([\d.eE+-]+)$/gm)
  const sys = sum(/^system_cpu_usage(?:\{[^}]*\})? ([\d.eE+-]+)$/gm)
  const pending = sum(/^hikaricp_connections_pending\{[^}]*\} ([\d.eE+-]+)$/gm)
  const active = sum(/^hikaricp_connections_active\{[^}]*\} ([\d.eE+-]+)$/gm)
  const heap = sum(/^jvm_memory_used_bytes\{[^}]*area="heap"[^}]*\} ([\d.eE+-]+)$/gm)
  const gc = sum(/^jvm_gc_pause_seconds_sum\{[^}]*\} ([\d.eE+-]+)$/gm)
  if (cpu !== null) serverCpu.add(cpu * 100, tags)
  if (sys !== null) systemCpu.add(sys * 100, tags)
  if (pending !== null) dbPending.add(pending, tags)
  if (active !== null) dbActive.add(active, tags)
  if (heap !== null) heapMb.add(heap / 1024 / 1024, tags)
  const now = Date.now()
  if (gc !== null && lastGc) gcMsPerSec.add(((gc - lastGc.value) * 1000) / ((now - lastGc.at) / 1000), tags)
  if (gc !== null) lastGc = { value: gc, at: now }
}

export default function ({ tokens }) {
  const step = currentStep()
  exec.vu.metrics.tags.step = step === null ? 'ramp' : String(step)
  if (__VU <= 2 && step !== null) probe(step)
  journey(tokens[(__VU - 1) % tokens.length])
}

export function handleSummary(data) {
  const metric = (key, stat) => data.metrics[key]?.values?.[stat]
  const rows = []
  let capacity = null
  let broke = null
  STEPS.forEach((vus, i) => {
    const s = `step:${i + 1}`
    const reqs = metric(`http_reqs{${s}}`, 'count') ?? 0
    const fail = metric(`http_req_failed{${s}}`, 'rate') ?? 0
    const read = metric(`http_req_duration{${s},kind:read}`, 'p(95)')
    const write = metric(`http_req_duration{${s},kind:write}`, 'p(95)')
    const ok = reqs > 0 && fail < LIMITS.fail && read < LIMITS.read && write < LIMITS.write
    if (ok && broke === null) capacity = vus
    if (!ok && broke === null) broke = vus
    const f = (v, d = 0) => (v === undefined || v === null ? '-' : v.toFixed(d))
    rows.push(
      `| ${vus} | ${f(reqs / HOLD_S, 1)} | ${f(fail * 100, 2)}% | ${f(read)} | ${f(write)} | ` +
        `${f(metric(`server_cpu_percent{${s}}`, 'avg'))}% / ${f(metric(`system_cpu_percent{${s}}`, 'avg'))}% | ` +
        `${f(metric(`db_active{${s}}`, 'avg'), 1)} / ${f(metric(`db_pending{${s}}`, 'max'))} | ` +
        `${f(metric(`heap_used_mb{${s}}`, 'max'))} | ${f(metric(`gc_ms_per_sec{${s}}`, 'avg'), 1)} | ${ok ? '✅' : '❌'} |`,
    )
  })
  const endpointRows = ENDPOINTS.map((name) => {
    const cells = STEPS.map((_, i) => {
      const v = metric(`http_req_duration{step:${i + 1},name:${name}}`, 'p(95)')
      return v === undefined ? '-' : v.toFixed(0)
    })
    return `| ${name} | ${cells.join(' | ')} |`
  })
  const md = [
    `## 처리 한계 측정 (계단: ${STEPS.join(' → ')} VU, 단계마다 ${RAMP_S}초 증가 + ${HOLD_S}초 유지)`,
    '',
    capacity === null
      ? '- **첫 단계부터 기준을 넘었어요.**'
      : broke === null
        ? `- **${capacity} VU 까지 모든 단계가 기준 안**이에요 (한계는 더 위).`
        : `- **처리 한계: ${capacity} VU** (${broke} VU 에서 기준을 넘음)`,
    `- 기준: 실패율 ${LIMITS.fail * 100}% 미만, 읽기 p95 ${LIMITS.read}ms, 쓰기 p95 ${LIMITS.write}ms`,
    '- 서버 지표는 유지 구간 평균 (DB 대기·힙은 최대). JVM CPU 는 백엔드 프로세스, 시스템 CPU 는 러너 전체 기준',
    '',
    '| VU | 초당 요청 | 실패율 | 읽기 p95(ms) | 쓰기 p95(ms) | CPU JVM / 시스템 | DB 커넥션 사용 / 대기(최대) | 힙(MB, 최대) | GC(ms/초) | 기준 |',
    '|---:|---:|---:|---:|---:|---:|---:|---:|---:|:---:|',
    ...rows,
    '',
    '### 엔드포인트별 p95 (ms)',
    '',
    `| 엔드포인트 | ${STEPS.map((v) => `${v} VU`).join(' | ')} |`,
    `|---|${STEPS.map(() => '---:').join('|')}|`,
    ...endpointRows,
    '',
  ].join('\n')
  return {
    stdout: md + '\n',
    'loadtest-summary.md': md,
    'loadtest-summary.json': JSON.stringify(data, null, 2),
  }
}
