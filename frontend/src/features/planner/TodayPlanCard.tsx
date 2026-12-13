import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { plannerQuery } from '@/api/queries'
import { Card, LinkButton } from '@/components/ui'
import { PlanBlockRow } from './PlanBlockRow'

/** 대시보드: 오늘의 계획 (없으면 플래너로 안내) */
export function TodayPlanCard() {
  const { data: plan, isPending } = useQuery(plannerQuery)
  if (isPending) return null
  const today = plan?.days.find((d) => d.today)

  if (!plan || !today || plan.stale) {
    return (
      <Card className="flex flex-wrap items-center gap-4">
        <div className="text-3xl">🗓️</div>
        <div className="min-w-0 flex-1">
          <p className="font-bold">{plan ? '이번 주 계획을 새로 짤 때예요' : 'AI 학습 플래너로 이번 주 계획 짜기'}</p>
          <p className="text-sm text-slate-500">시험 D-day 와 과목별 공부 시간을 보고 7일 계획을 25분 단위로 나눠 드려요.</p>
        </div>
        <LinkButton to="/planner">{plan ? '새 계획 짜기' : '계획 짜기'}</LinkButton>
      </Card>
    )
  }

  const study = today.blocks.filter((b) => b.kind === 'STUDY' && b.doneMinutes !== null)
  const done = study.filter((b) => (b.doneMinutes ?? 0) >= b.minutes).length
  return (
    <Card>
      <div className="flex items-baseline justify-between gap-2">
        <p className="font-bold">🗓️ 오늘의 계획</p>
        <p className="text-xs text-slate-500">
          {study.length > 0 && `${done}/${study.length} 완료 · `}
          <Link to="/planner" className="text-brand-600 hover:underline">
            주간 계획
          </Link>
        </p>
      </div>
      <ul className="mt-3 space-y-2">
        {today.blocks.map((b, i) => (
          <PlanBlockRow key={i} block={b} today />
        ))}
      </ul>
    </Card>
  )
}
