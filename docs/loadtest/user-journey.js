// k6 부하 테스트: 로그인한 학습자의 하루 (대시보드 → 집중 기록 저장 → 리그·분석·랭킹)
//
// 실행: k6 run -e BASE_URL=http://localhost:8080 docs/loadtest/user-journey.js
//  - 서버는 요청 제한을 풀고 띄운다: RATE_LIMIT_AUTH=100000 RATE_LIMIT_API=100000
//    (실제 서비스는 IP 당 제한이 있지만, 부하 발생기는 IP 하나로 수백 명을 흉내 내기 때문)
//  - 대량 데이터와 함께: SPRING_PROFILES_ACTIVE=local,loadtest (회원 2만 · 학습 기록 60만 건)
//  - GitHub Actions 의 Load test 워크플로가 MySQL 8.4 로 같은 걸 돌리고 결과 표를 남긴다
//
// 가상 사용자(VU) 한 명 = 회원 한 명. 한 바퀴는 실제 사용 흐름을 흉내 내고 사이사이 생각하는 시간(1~3초)을 둔다.
import http from 'k6/http'
import { check, group, sleep } from 'k6'

const BASE = __ENV.BASE_URL || 'http://localhost:8080'
const USERS = Number(__ENV.USERS || 100)
const PEAK = Number(__ENV.PEAK_VUS || 100)

export const options = {
  setupTimeout: '5m',
  scenarios: {
    learners: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '1m', target: PEAK / 2 },
        { duration: '2m', target: PEAK },
        { duration: '1m', target: PEAK },
        { duration: '30s', target: 0 },
      ],
      gracefulRampDown: '10s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{kind:read}': ['p(95)<300'],
    'http_req_duration{kind:write}': ['p(95)<500'],
    // 계산이 많은 화면 (요청할 때마다 기록을 모아 계산)
    'http_req_duration{name:analytics}': ['p(95)<800'],
    'http_req_duration{name:game_me}': ['p(95)<800'],
    'http_req_duration{name:league}': ['p(95)<500'],
    checks: ['rate>0.99'],
    // 엔드포인트별 지표를 표로 남기려고 넉넉한 기준을 건다 (k6 는 기준이 걸린 태그만 따로 집계한다)
    ...Object.fromEntries(
      ['summary', 'goal_status', 'unread', 'card_stats', 'my_studies', 'record', 'ranking'].map((n) => [`http_req_duration{name:${n}}`, ['p(95)<2000']]),
    ),
  },
  summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
}

const json = { 'Content-Type': 'application/json' }

/** 테스트용 회원을 만들고 토큰을 받는다 (실행마다 새 이메일) */
export function setup() {
  const run = Date.now()
  const tokens = []
  for (let i = 0; i < USERS; i++) {
    const email = `lt-${run}-${i}@load.studyon.dev`
    http.post(`${BASE}/api/auth/signup`, JSON.stringify({
      email, password: 'password1234', nickname: `부하${i}`, interests: ['IT_PROGRAMMING'],
      agreeTerms: true, agreePrivacy: true, ageOver14: true,
    }), { headers: json, tags: { name: 'signup' } })
    const res = http.post(`${BASE}/api/auth/login`, JSON.stringify({ email, password: 'password1234' }),
      { headers: json, tags: { name: 'login' } })
    if (res.status === 200) tokens.push(res.json('accessToken'))
  }
  if (tokens.length === 0) throw new Error('테스트 회원을 만들지 못했어요. 서버 주소와 요청 제한 설정을 확인하세요.')
  return { tokens }
}

export default function ({ tokens }) {
  journey(tokens[(__VU - 1) % tokens.length])
}

/** 학습자 한 바퀴 (capacity.js 도 같은 흐름을 쓴다) */
export function journey(token) {
  const auth = { Authorization: `Bearer ${token}` }
  const get = (path, name) => ['GET', `${BASE}/api${path}`, null, { headers: auth, tags: { name, kind: 'read' } }]

  group('대시보드', () => {
    const res = http.batch([
      get('/study-logs/me/summary', 'summary'),
      get('/study-logs/me/goal-status', 'goal_status'),
      get('/game/me', 'game_me'),
      get('/notifications/unread-count', 'unread'),
      get('/flashcards/stats', 'card_stats'),
      get('/studies/me?page=0', 'my_studies'),
    ])
    res.forEach((r) => check(r, { 'dashboard 200': (x) => x.status === 200 }))
  })
  sleep(1 + Math.random() * 2)

  group('집중 기록 저장', () => {
    const end = new Date(Date.now() - 1000)
    const minutes = 20 + Math.floor(Math.random() * 40)
    const start = new Date(end.getTime() - minutes * 60_000)
    const res = http.post(`${BASE}/api/study-logs`, JSON.stringify({
      startedAt: start.toISOString(), endedAt: end.toISOString(),
      focusSeconds: Math.floor(minutes * 60 * (0.75 + Math.random() * 0.25)),
      postureWarnings: Math.floor(Math.random() * 4), postureScore: 60 + Math.floor(Math.random() * 40),
      postureIssues: { FORWARD_HEAD: Math.floor(Math.random() * 3) },
    }), { headers: { ...auth, ...json }, tags: { name: 'record', kind: 'write' } })
    check(res, { 'record 201': (r) => r.status === 201 })
  })
  sleep(1 + Math.random() * 2)

  group('리그 · 분석 · 랭킹', () => {
    const res = http.batch([
      get('/game/league', 'league'),
      get('/analytics/me', 'analytics'),
      get('/rankings/members?period=WEEK&limit=20', 'ranking'),
    ])
    res.forEach((r) => check(r, { 'insight 200': (x) => x.status === 200 }))
  })
  sleep(2 + Math.random() * 3)
}

/** GitHub Actions Summary 에 붙일 마크다운 표 + 원본 JSON */
export function handleSummary(data) {
  const rows = []
  for (const [key, m] of Object.entries(data.metrics)) {
    const match = key.match(/^http_req_duration\{(name|kind):(.+)\}$/)
    if (!match || !m.values) continue
    const v = m.values
    const ok = m.thresholds ? Object.values(m.thresholds).every((t) => t.ok) : true
    rows.push(`| ${match[1] === 'kind' ? `**${match[2]} 전체**` : match[2]} | ${v.med.toFixed(0)} | ${v['p(95)'].toFixed(0)} | ${v['p(99)'].toFixed(0)} | ${v.max.toFixed(0)} | ${ok ? '✅' : '❌'} |`)
  }
  const reqs = data.metrics.http_reqs.values
  const failed = data.metrics.http_req_failed.values.rate
  const md = [
    `## 부하 테스트: 로그인 사용자 여정 (최대 ${PEAK} VU)`,
    '',
    `- 요청 ${reqs.count}건, 초당 ${reqs.rate.toFixed(1)}건, 실패율 ${(failed * 100).toFixed(2)}%`,
    `- 반복(여정) ${data.metrics.iterations.values.count}회`,
    '',
    '| 엔드포인트 | 중앙값(ms) | p95(ms) | p99(ms) | 최대(ms) | 기준 |',
    '|---|---:|---:|---:|---:|:---:|',
    ...rows.sort(),
    '',
  ].join('\n')
  return {
    stdout: md + '\n',
    'loadtest-summary.md': md,
    'loadtest-summary.json': JSON.stringify(data, null, 2),
  }
}
