import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { adminSystemQuery } from '@/api/queries'
import type { SystemSample } from '@/api/types'
import { Card, PageLoader } from '@/components/ui'
import { BarChart } from '@/features/analytics/charts'

const RANGES: [number, string][] = [
  [60, '1시간'],
  [360, '6시간'],
  [1440, '24시간'],
]

const hhmm = (iso: string) => iso.slice(11, 16)

/** 운영자 화면 "시스템 상태": 앱이 1분마다 찍어 둔 지표 (Grafana 없이) */
export function SystemPanel() {
  const [minutes, setMinutes] = useState(60)
  const { data, isPending, dataUpdatedAt } = useQuery(adminSystemQuery(minutes))
  if (isPending) return <PageLoader />
  if (!data) return null
  const { current: c, samples } = data
  const recentErrors = samples.reduce((n, s) => n + s.serverErrors, 0)
  const recentRequests = samples.reduce((n, s) => n + s.requests, 0)
  const tiles: { label: string; value: string; sub?: string; tone?: 'good' | 'warn' | 'bad' }[] = [
    {
      label: `${c.sloMs}ms 안에 응답`,
      value: c.withinSloPercent === null ? '—' : `${c.withinSloPercent}%`,
      sub: '서버 시작 이후',
      tone: c.withinSloPercent === null ? undefined : c.withinSloPercent >= 95 ? 'good' : c.withinSloPercent >= 90 ? 'warn' : 'bad',
    },
    {
      label: '5xx 오류',
      value: `${recentErrors}건`,
      sub: `최근 ${RANGES.find((r) => r[0] === minutes)?.[1]} 요청 ${recentRequests.toLocaleString()}건 중`,
      tone: recentErrors === 0 ? 'good' : recentErrors / Math.max(1, recentRequests) < 0.01 ? 'warn' : 'bad',
    },
    { label: '힙 메모리', value: `${c.heapUsedMb} / ${c.heapMaxMb}MB`, sub: `GC ${c.gcPauses}회 · ${c.gcPauseMs}ms` },
    { label: 'CPU (프로세스)', value: `${c.cpuPercent}%`, sub: `스레드 ${c.threads}개` },
    {
      label: 'DB 커넥션',
      value: `${c.dbActive} / ${c.dbMax}`,
      sub: `유휴 ${c.dbIdle} · 대기 ${c.dbPending}`,
      tone: c.dbPending > 0 ? 'warn' : 'good',
    },
    { label: '가동 시간', value: uptime(c.uptimeMinutes), sub: `누적 요청 ${c.requests.toLocaleString()}건` },
  ]

  const series: { title: string; caption: string; value: (s: SystemSample) => number | null; format: (v: number) => string; max?: number }[] = [
    { title: '분당 요청', caption: '분당 요청 수', value: (s) => s.requests, format: (v) => `${v}건` },
    { title: '평균 응답 시간', caption: '평균 응답 시간', value: (s) => s.meanMs, format: (v) => `${v}ms` },
    { title: `${c.sloMs}ms 안에 응답한 비율`, caption: 'SLO 비율', value: (s) => s.withinSloPercent, format: (v) => `${v}%`, max: 100 },
    { title: '5xx 오류', caption: '분당 5xx 오류', value: (s) => s.serverErrors, format: (v) => `${v}건` },
    { title: '힙 메모리', caption: '힙 사용량', value: (s) => s.heapUsedMb, format: (v) => `${v}MB`, max: c.heapMaxMb || undefined },
    { title: 'CPU', caption: '프로세스 CPU', value: (s) => s.cpuPercent, format: (v) => `${v}%`, max: 100 },
  ]

  return (
    <section className="space-y-4" aria-label="시스템 상태">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold">시스템 상태</h2>
          <p className="text-xs text-slate-400">
            앱이 1분마다 찍는 지표 · 30초마다 새로고침 · {new Date(dataUpdatedAt).toLocaleTimeString('ko-KR')} 기준
          </p>
        </div>
        <div className="inline-flex rounded-xl bg-slate-100 p-1">
          {RANGES.map(([m, label]) => (
            <button
              key={m}
              onClick={() => setMinutes(m)}
              className={clsx(
                'rounded-lg px-3 py-1 text-sm font-semibold',
                minutes === m ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500 hover:text-slate-700',
              )}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      <dl className="grid grid-cols-2 gap-3 md:grid-cols-3 lg:grid-cols-6">
        {tiles.map((t) => (
          <div key={t.label} className="rounded-2xl bg-white p-4 shadow-sm ring-1 ring-slate-100">
            <dt className="flex items-center gap-1.5 text-xs text-slate-500">
              {t.tone && (
                <span
                  aria-label={t.tone === 'good' ? '정상' : t.tone === 'warn' ? '주의' : '위험'}
                  className={clsx('size-2 rounded-full', t.tone === 'good' && 'bg-emerald-500', t.tone === 'warn' && 'bg-amber-500', t.tone === 'bad' && 'bg-rose-500')}
                />
              )}
              {t.label}
            </dt>
            <dd className="mt-1 text-lg font-bold tabular-nums">{t.value}</dd>
            {t.sub && <dd className="text-[11px] text-slate-400">{t.sub}</dd>}
          </div>
        ))}
      </dl>

      {samples.length === 0 ? (
        <Card>
          <p className="text-sm text-slate-500">서버가 막 시작했어요. 1~2분 뒤부터 그래프가 쌓여요.</p>
        </Card>
      ) : (
        <Card>
          <div className="grid gap-6 md:grid-cols-2 lg:grid-cols-3">
            {series.map((g) => (
              <div key={g.title}>
                <h3 className="mb-2 text-sm font-semibold text-slate-600">{g.title}</h3>
                <BarChart
                  caption={g.caption}
                  height={80}
                  max={g.max}
                  format={g.format}
                  every={Math.ceil(samples.length / 4)}
                  data={samples.map((s) => ({
                    key: s.at,
                    label: hhmm(s.at),
                    value: g.value(s),
                    tip: `${hhmm(s.at)} · ${g.value(s) === null ? '요청 없음' : g.format(g.value(s) as number)}`,
                  }))}
                />
              </div>
            ))}
          </div>
        </Card>
      )}

      <div className="grid gap-4 lg:grid-cols-[2fr_1fr]">
        <Card className="overflow-x-auto">
          <h3 className="font-bold">엔드포인트 (서버가 쓴 시간이 큰 순)</h3>
          <p className="text-xs text-slate-400">
            서버 시작 이후 누적. 평균 × 요청 수가 큰 API 가 먼저 손볼 곳이에요. AI 스트리밍(/stream)은 일부러 길게 열어 두는 연결이라 위쪽 응답 목표에서는 뺐어요.
          </p>
          <table className="mt-3 w-full min-w-[560px] text-sm">
            <thead>
              <tr className="text-left text-xs text-slate-400">
                <th className="py-1 font-medium">API</th>
                <th className="py-1 text-right font-medium">요청</th>
                <th className="py-1 text-right font-medium">평균</th>
                <th className="py-1 text-right font-medium">최대</th>
                <th className="py-1 text-right font-medium">{c.sloMs}ms 안</th>
                <th className="py-1 text-right font-medium">4xx · 5xx</th>
              </tr>
            </thead>
            <tbody>
              {data.endpoints.map((e) => (
                <tr key={e.method + e.uri} className="border-t border-slate-100">
                  <td className="py-1.5 font-mono text-xs">
                    <span className="mr-1.5 text-slate-400">{e.method}</span>
                    {e.uri}
                  </td>
                  <td className="py-1.5 text-right tabular-nums">{e.requests.toLocaleString()}</td>
                  <td className="py-1.5 text-right tabular-nums">{e.meanMs}ms</td>
                  <td className="py-1.5 text-right tabular-nums text-slate-500">{e.maxMs}ms</td>
                  <td className={clsx('py-1.5 text-right tabular-nums', (e.withinSloPercent ?? 100) < 90 && 'font-bold text-rose-600')}>
                    {e.withinSloPercent === null ? '—' : `${e.withinSloPercent}%`}
                  </td>
                  <td className={clsx('py-1.5 text-right tabular-nums', e.serverErrors > 0 && 'font-bold text-rose-600')}>
                    {e.clientErrors} · {e.serverErrors}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
        <div className="space-y-4">
          <Card>
            <h3 className="font-bold">캐시 적중률</h3>
            <ul className="mt-2 space-y-1 text-sm">
              {data.caches.length === 0 && <li className="text-slate-400">아직 기록이 없어요</li>}
              {data.caches.map((k) => (
                <li key={k.name} className="flex justify-between">
                  <span>{k.name}</span>
                  <span className="tabular-nums">
                    {k.hitPercent === null ? '—' : `${k.hitPercent}%`}{' '}
                    <span className="text-xs text-slate-400">
                      ({k.hits}/{k.hits + k.misses})
                    </span>
                  </span>
                </li>
              ))}
            </ul>
          </Card>
          <KeyCounts title="AI 호출 (기능·결과)" values={data.ai} empty="AI 키가 없거나 아직 호출이 없어요" />
          <KeyCounts title="로그인" values={data.logins} empty="아직 로그인이 없어요" />
        </div>
      </div>
    </section>
  )
}

function KeyCounts({ title, values, empty }: { title: string; values: Record<string, number>; empty: string }) {
  const entries = Object.entries(values).sort((a, b) => b[1] - a[1])
  return (
    <Card>
      <h3 className="font-bold">{title}</h3>
      <ul className="mt-2 space-y-1 text-sm">
        {entries.length === 0 && <li className="text-slate-400">{empty}</li>}
        {entries.map(([k, v]) => (
          <li key={k} className="flex justify-between">
            <span className={clsx(/failure|empty/.test(k) && 'text-rose-600')}>{k}</span>
            <span className="tabular-nums">{v.toLocaleString()}</span>
          </li>
        ))}
      </ul>
    </Card>
  )
}

function uptime(minutes: number) {
  const d = Math.floor(minutes / 1440)
  const h = Math.floor((minutes % 1440) / 60)
  const m = minutes % 60
  return d > 0 ? `${d}일 ${h}시간` : h > 0 ? `${h}시간 ${m}분` : `${m}분`
}
