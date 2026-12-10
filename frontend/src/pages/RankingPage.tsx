import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { Link } from 'react-router'
import { rankingQuery } from '@/api/queries'
import type { RankingPeriod } from '@/api/types'
import { Card, EmptyState, PageHeader, PageLoader } from '@/components/ui'
import { formatDuration } from '@/lib/format'
import { useAuthStore } from '@/stores/auth'

const PERIODS: [RankingPeriod, string][] = [
  ['DAY', '오늘'],
  ['WEEK', '최근 7일'],
  ['MONTH', '최근 30일'],
]

export default function RankingPage() {
  const [type, setType] = useState<'members' | 'studies'>('members')
  const [period, setPeriod] = useState<RankingPeriod>('WEEK')
  const { data = [], isPending } = useQuery(rankingQuery(type, period))
  const myId = useAuthStore((s) => s.member?.id)

  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader title="집중 랭킹" description="집중 모드와 화상 스터디에서 기록한 시간 기준이에요." />

      <div className="flex flex-wrap items-center justify-between gap-3">
        <Segmented
          value={type}
          onChange={setType}
          options={[
            ['members', '개인'],
            ['studies', '스터디'],
          ]}
        />
        <Segmented value={period} onChange={setPeriod} options={PERIODS} />
      </div>

      <div className="mt-6">
        {isPending ? (
          <PageLoader />
        ) : data.length === 0 ? (
          <EmptyState title="아직 기록이 없어요" description="첫 번째 주인공이 되어보세요!" />
        ) : (
          <Card className="divide-y divide-slate-100 p-0">
            {data.map((item) => {
              const isMe = type === 'members' && item.id === myId
              const name = <span className="truncate font-medium">{item.name}</span>
              return (
                <div key={item.id} className={clsx('flex items-center gap-4 px-5 py-3.5', isMe && 'bg-brand-50/60')}>
                  <span
                    className={clsx(
                      'flex size-8 shrink-0 items-center justify-center rounded-full text-sm font-bold',
                      item.rank === 1 && 'bg-amber-100 text-amber-700',
                      item.rank === 2 && 'bg-slate-200 text-slate-700',
                      item.rank === 3 && 'bg-orange-100 text-orange-700',
                      item.rank > 3 && 'text-slate-400',
                    )}
                  >
                    {item.rank}
                  </span>
                  <div className="min-w-0 flex-1">
                    {type === 'studies' ? (
                      <Link to={`/studies/${item.id}`} className="hover:text-brand-600">
                        {name}
                      </Link>
                    ) : (
                      name
                    )}
                    {isMe && <span className="ml-2 text-xs font-semibold text-brand-600">나</span>}
                  </div>
                  <span className="font-semibold tabular-nums text-slate-700">{formatDuration(item.totalSeconds)}</span>
                </div>
              )
            })}
          </Card>
        )}
      </div>
    </div>
  )
}

function Segmented<T extends string>({
  value,
  onChange,
  options,
}: {
  value: T
  onChange: (v: T) => void
  options: [T, string][]
}) {
  return (
    <div className="inline-flex rounded-xl bg-slate-100 p-1">
      {options.map(([key, label]) => (
        <button
          key={key}
          onClick={() => onChange(key)}
          className={clsx(
            'rounded-lg px-3.5 py-1.5 text-sm font-semibold transition',
            value === key ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-500 hover:text-slate-700',
          )}
        >
          {label}
        </button>
      ))}
    </div>
  )
}
