import { clsx } from 'clsx'
import type { ReactNode } from 'react'

export interface BarDatum {
  key: string | number
  label: string
  value: number | null
  /** 툴팁 문구 (없으면 label: value) */
  tip?: string
  highlight?: boolean
}

/**
 * 세로 막대 (한 축, 한 계열). 막대 위 호버 툴팁, 값이 없으면(null) 회색 점선.
 * 접근성: 각 막대에 aria-label, 표 보기는 차트 아래 details.
 */
export function BarChart({
  data,
  max,
  height = 120,
  format = (v) => String(v),
  every = 1,
  caption,
}: {
  data: BarDatum[]
  max?: number
  height?: number
  format?: (v: number) => string
  /** x축 라벨을 몇 개마다 보여줄지 (24시간 → 3) */
  every?: number
  caption: string
}) {
  const top = Math.max(1, max ?? Math.max(0, ...data.map((d) => d.value ?? 0)))
  return (
    <figure>
      <div className="flex items-end gap-[2px]" style={{ height }} role="list" aria-label={caption}>
        {data.map((d) => {
          const text = d.tip ?? `${d.label}: ${d.value === null ? '기록 부족' : format(d.value)}`
          return (
            <div key={d.key} role="listitem" aria-label={text} className="group relative flex h-full flex-1 items-end justify-center">
              {d.value === null ? (
                <div className="w-full border-b border-dashed border-slate-200" />
              ) : (
                <div
                  className={clsx(
                    'w-full max-w-8 rounded-t-[4px] transition-colors',
                    d.highlight ? 'bg-brand-600' : 'bg-brand-300 group-hover:bg-brand-500',
                  )}
                  style={{ height: `${Math.max(d.value > 0 ? 2 : 0, (d.value / top) * 100)}%` }}
                />
              )}
              <Tip>{text}</Tip>
            </div>
          )
        })}
      </div>
      <div className="mt-1.5 flex gap-[2px] border-t border-slate-200 pt-1 text-[10px] text-slate-400">
        {data.map((d, i) => (
          <span key={d.key} className={clsx('flex-1 text-center', d.highlight && 'font-bold text-slate-600')}>
            {i % every === 0 ? d.label : ''}
          </span>
        ))}
      </div>
      <TableView caption={caption} rows={data.map((d) => [d.label, d.value === null ? '—' : format(d.value)])} />
    </figure>
  )
}

/** 요일 × 시간 히트맵 (한 색 농도: 진할수록 많이) */
export function Heatmap({ minutes, max, labels }: { minutes: number[][]; max: number; labels: string[] }) {
  const step = (v: number) => (v === 0 || max === 0 ? 0 : Math.min(4, Math.ceil((v / max) * 4)))
  const tones = ['bg-slate-100', 'bg-brand-100', 'bg-brand-300', 'bg-brand-500', 'bg-brand-700']
  return (
    <figure>
      <div className="overflow-x-auto">
        <div className="min-w-[560px]">
          {minutes.map((row, d) => (
            <div key={d} className="flex items-center gap-[2px] py-[1px]">
              <span className="w-6 shrink-0 text-[11px] text-slate-500">{labels[d]}</span>
              {row.map((v, h) => (
                <div key={h} className="group relative h-5 flex-1">
                  <div
                    className={clsx('h-full rounded-[3px] ring-slate-900/30 group-hover:ring-1', tones[step(v)])}
                    aria-label={`${labels[d]}요일 ${h}시 ${v}분`}
                    role="img"
                  />
                  <Tip>
                    {labels[d]} {h}시 · {v}분
                  </Tip>
                </div>
              ))}
            </div>
          ))}
          <div className="flex gap-[2px] pl-6 text-[10px] text-slate-400">
            {Array.from({ length: 24 }, (_, h) => (
              <span key={h} className="flex-1 text-center">
                {h % 3 === 0 ? h : ''}
              </span>
            ))}
          </div>
        </div>
      </div>
      <div className="mt-2 flex items-center justify-end gap-1 text-[11px] text-slate-400">
        적음
        {tones.map((t) => (
          <span key={t} className={clsx('size-3 rounded-[3px]', t)} />
        ))}
        많음
      </div>
    </figure>
  )
}

function Tip({ children }: { children: ReactNode }) {
  return (
    <span className="pointer-events-none absolute bottom-full left-1/2 z-10 mb-1 hidden -translate-x-1/2 rounded-md bg-slate-900 px-2 py-1 text-[11px] whitespace-nowrap text-white shadow group-hover:block">
      {children}
    </span>
  )
}

export function TableView({ caption, rows }: { caption: string; rows: [string, string][] }) {
  return (
    <details className="mt-2 text-xs text-slate-500">
      <summary className="cursor-pointer select-none">표로 보기</summary>
      <table className="mt-1 w-full">
        <caption className="sr-only">{caption}</caption>
        <tbody>
          {rows.map(([k, v]) => (
            <tr key={k} className="border-t border-slate-100">
              <th className="py-0.5 text-left font-normal">{k}</th>
              <td className="py-0.5 text-right tabular-nums">{v}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </details>
  )
}
