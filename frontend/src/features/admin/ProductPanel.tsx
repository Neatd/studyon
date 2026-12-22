import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { adminProductQuery } from '@/api/queries'
import type { ProductMetrics } from '@/api/types'
import { Card } from '@/components/ui'

/**
 * 운영 → 제품 지표. 색은 하나의 체계로: 계열 1 파랑 · 계열 2 주황, 크기는 파랑 한 색의 밝기 단계.
 * 숫자는 색이 아니라 글자로 항상 보이게 (막대 옆 직접 표기, 재방문표는 칸마다 %)
 */
const SERIES_1 = '#257de0'
const SERIES_2 = '#f47230'
/** 순차 단계(파랑 100→700): 비율이 클수록 진하게 */
const BLUE_RAMP = ['#cce3fd', '#b6d5f8', '#9dc8f7', '#84b9f3', '#6aabf1', '#519ced', '#338ced', '#257de0', '#2370cd', '#1b64be', '#1757ac', '#0f4a96', '#0e3d7e']

const pct = (v: number) => `${Math.round(v * 100)}%`
const md = (iso: string) => `${Number(iso.slice(5, 7))}/${Number(iso.slice(8, 10))}`

export function ProductPanel() {
  const { data } = useQuery(adminProductQuery)
  if (!data) return null
  const { overview } = data

  return (
    <section className="space-y-4" aria-labelledby="product-metrics">
      <div>
        <h2 id="product-metrics" className="text-lg font-bold">
          제품 지표
        </h2>
        <p className="text-sm text-slate-500">활성 = 그날 로그인해서 무엇이든 한 회원. 행동은 조회가 아닌 저장·질문·풀이·참여만 세요.</p>
      </div>
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <Tile label="오늘 활성 (DAU)" value={overview.dau.toLocaleString()} />
        <Tile label="7일 활성 (WAU)" value={overview.wau.toLocaleString()} />
        <Tile label="28일 활성 (MAU)" value={overview.mau.toLocaleString()} />
        <Tile label="고착도 (평균 DAU ÷ MAU)" value={pct(overview.stickiness)} sub="한 달에 며칠 오는지의 비율" />
      </div>
      <DailyActive daily={data.daily} />
      <div className="grid gap-4 lg:grid-cols-2">
        <Funnel funnel={data.funnel} />
        <Features features={data.features} wau={overview.wau} />
      </div>
      <Retention cohorts={data.cohorts} />
    </section>
  )
}

function Tile({ label, value, sub }: { label: string; value: string; sub?: string }) {
  return (
    <Card className="p-4">
      <p className="text-xs text-slate-500">{label}</p>
      <p className="mt-1 text-2xl font-bold tabular-nums">{value}</p>
      {sub && <p className="text-xs text-slate-400">{sub}</p>}
    </Card>
  )
}

function Legend({ items }: { items: [string, string][] }) {
  return (
    <ul className="flex flex-wrap gap-3 text-xs text-slate-500">
      {items.map(([label, color]) => (
        <li key={label} className="flex items-center gap-1.5">
          <span aria-hidden className="size-2.5 rounded-sm" style={{ background: color }} />
          {label}
        </li>
      ))}
    </ul>
  )
}

function DailyActive({ daily }: { daily: ProductMetrics['daily'] }) {
  const [hover, setHover] = useState<number | null>(null)
  const max = Math.max(1, ...daily.map((d) => d.active))
  const point = hover === null ? null : daily[hover]
  const split = (d: ProductMetrics['daily'][number]) => {
    const fresh = Math.min(d.newcomers, d.active)
    return { fresh, returning: d.active - fresh }
  }

  return (
    <Card>
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <p className="text-sm font-semibold text-slate-700">최근 28일 활성 회원</p>
        <Legend items={[['기존 회원', SERIES_1], ['그날 가입', SERIES_2]]} />
      </div>
      <div className="relative mt-4">
        {point && (
          <div
            role="status"
            className="pointer-events-none absolute -top-2 z-10 -translate-x-1/2 -translate-y-full rounded-lg bg-white px-2.5 py-1.5 text-xs shadow-md ring-1 ring-slate-200"
            style={{ left: `${((hover! + 0.5) / daily.length) * 100}%` }}
          >
            <p className="font-semibold text-slate-700">
              {md(point.date)} · 활성 {point.active}명
            </p>
            <p className="text-slate-500">
              기존 {split(point).returning} · 그날 가입 {split(point).fresh}
            </p>
          </div>
        )}
        <div className="flex h-36 items-end border-b border-[#e7e7e7]" onMouseLeave={() => setHover(null)}>
          {daily.map((d, i) => {
            const { fresh, returning } = split(d)
            return (
              <div
                key={d.date}
                className="flex h-full flex-1 flex-col justify-end px-px"
                onMouseEnter={() => setHover(i)}
                aria-label={`${d.date} 활성 ${d.active}명, 그날 가입 ${fresh}명`}
              >
                {/* 쌓은 막대: 위쪽 끝만 둥글게, 두 칸 사이 2px 띄움 */}
                {fresh > 0 && (
                  <div
                    className="w-full rounded-t-[4px]"
                    style={{ height: `${(fresh / max) * 100}%`, background: SERIES_2, opacity: hover === null || hover === i ? 1 : 0.55 }}
                  />
                )}
                {returning > 0 && (
                  <div
                    className={fresh > 0 ? 'mt-[2px] w-full' : 'w-full rounded-t-[4px]'}
                    style={{ height: `${(returning / max) * 100}%`, background: SERIES_1, opacity: hover === null || hover === i ? 1 : 0.55 }}
                  />
                )}
              </div>
            )
          })}
        </div>
        <div className="mt-1 flex justify-between text-[11px] text-slate-500">
          <span>{md(daily[0].date)}</span>
          <span>최대 {max}명</span>
          <span>오늘</span>
        </div>
      </div>
      <details className="mt-3 text-xs text-slate-500">
        <summary className="cursor-pointer">표로 보기</summary>
        <table className="mt-2 w-full text-left tabular-nums">
          <thead>
            <tr className="text-slate-400">
              <th className="py-0.5 font-medium">날짜</th>
              <th className="font-medium">활성</th>
              <th className="font-medium">그날 가입</th>
            </tr>
          </thead>
          <tbody>
            {[...daily].reverse().map((d) => (
              <tr key={d.date} className="border-t border-slate-100">
                <td className="py-0.5">{d.date}</td>
                <td>{d.active}</td>
                <td>{d.newcomers}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </Card>
  )
}

function Funnel({ funnel }: { funnel: ProductMetrics['funnel'] }) {
  const first = Math.max(1, funnel.steps[0]?.members ?? 0)
  return (
    <Card>
      <p className="text-sm font-semibold text-slate-700">가입 퍼널</p>
      <p className="text-xs text-slate-500">
        {md(funnel.from)}~{md(funnel.to)} 가입자 (가입 후 2주가 다 지난 사람만)
      </p>
      {funnel.steps[0]?.members === 0 ? (
        <p className="mt-6 text-sm text-slate-400">아직 2주가 지난 가입자가 없어요.</p>
      ) : (
        <ol className="mt-4 space-y-3" aria-label="가입 퍼널 단계">
          {funnel.steps.map((s, i) => (
            <li key={s.key}>
              <div className="flex justify-between text-xs">
                <span className="text-slate-600">
                  {i + 1}. {s.label}
                </span>
                <span className="font-semibold tabular-nums text-slate-700">
                  {s.members.toLocaleString()}명 · {pct(s.rate)}
                </span>
              </div>
              <div className="mt-1 h-3 rounded-[4px] bg-slate-100">
                <div className="h-3 rounded-[4px]" style={{ width: `${(s.members / first) * 100}%`, minWidth: s.members ? 4 : 0, background: SERIES_1 }} />
              </div>
            </li>
          ))}
        </ol>
      )}
    </Card>
  )
}

function Features({ features, wau }: { features: ProductMetrics['features']; wau: number }) {
  const sorted = [...features].sort((a, b) => b.members - a.members)
  return (
    <Card>
      <p className="text-sm font-semibold text-slate-700">기능별 사용 (최근 7일)</p>
      <p className="text-xs text-slate-500">7일 활성 {wau.toLocaleString()}명 중 그 기능으로 무언가 한 사람</p>
      <ul className="mt-4 space-y-3" aria-label="기능별 사용">
        {sorted.map((f) => {
          const diff = f.members - f.previousMembers
          return (
            <li key={f.feature}>
              <div className="flex justify-between gap-2 text-xs">
                <span className="text-slate-600">{f.label}</span>
                <span className="tabular-nums text-slate-700">
                  <b>{f.members.toLocaleString()}명</b> · {pct(f.share)}
                  <span className="ml-1.5 text-slate-500">
                    {diff === 0 ? '지난주와 같음' : `지난주보다 ${diff > 0 ? '▲' : '▼'}${Math.abs(diff)}`}
                  </span>
                </span>
              </div>
              <div className="mt-1 h-2.5 rounded-[4px] bg-slate-100">
                <div className="h-2.5 rounded-[4px]" style={{ width: `${f.share * 100}%`, minWidth: f.members ? 4 : 0, background: SERIES_1 }} />
              </div>
            </li>
          )
        })}
      </ul>
    </Card>
  )
}

function cellStyle(rate: number) {
  const i = Math.min(BLUE_RAMP.length - 1, Math.round(rate * (BLUE_RAMP.length - 1)))
  return { background: BLUE_RAMP[i], color: i >= 7 ? '#ffffff' : '#191919' }
}

function Retention({ cohorts }: { cohorts: ProductMetrics['cohorts'] }) {
  const weeks = cohorts[0]?.rates.length ?? 0
  return (
    <Card>
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <div>
          <p className="text-sm font-semibold text-slate-700">주별 재방문</p>
          <p className="text-xs text-slate-500">가입한 주(월요일 시작) 별로, k주 뒤 그 주에 한 번이라도 다시 온 비율. * 는 아직 진행 중인 주</p>
        </div>
        <div className="flex items-center gap-1.5 text-[11px] text-slate-500" aria-hidden>
          0%
          <span className="h-2.5 w-24 rounded-sm" style={{ background: `linear-gradient(to right, ${BLUE_RAMP[0]}, ${BLUE_RAMP[BLUE_RAMP.length - 1]})` }} />
          100%
        </div>
      </div>
      <div className="mt-4 overflow-x-auto">
        <table className="w-full min-w-[560px] border-separate border-spacing-[2px] text-center text-xs tabular-nums">
          <thead>
            <tr className="text-slate-500">
              <th className="px-2 py-1 text-left font-medium">가입 주</th>
              <th className="px-2 py-1 text-right font-medium">가입</th>
              {Array.from({ length: weeks }, (_, k) => (
                <th key={k} className="px-1 py-1 font-medium">
                  {k === 0 ? '가입 주' : `${k}주 뒤`}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {[...cohorts].reverse().map((c) => (
              <tr key={c.weekStart}>
                <th scope="row" className="px-2 py-1 text-left font-medium text-slate-600">
                  {md(c.weekStart)}~
                </th>
                <td className="px-2 py-1 text-right text-slate-700">{c.size}</td>
                {c.rates.map((r, k) =>
                  r === null ? (
                    <td key={k} className="rounded-[4px] bg-slate-50 text-slate-300">
                      {c.size === 0 && k === 0 ? '—' : ''}
                    </td>
                  ) : (
                    <td key={k} className="rounded-[4px] px-1 py-1.5 font-semibold" style={cellStyle(r)} title={k === c.partialWeek ? '진행 중인 주' : undefined}>
                      {pct(r)}
                      {k === c.partialWeek && '*'}
                    </td>
                  ),
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Card>
  )
}
