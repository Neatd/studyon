import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useGeneratePlan } from '@/api/mutations'
import { plannerQuery } from '@/api/queries'
import { Button, Card, PageLoader } from '@/components/ui'
import { PlanBlockRow } from '@/features/planner/PlanBlockRow'

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

function dayLabel(date: string) {
  const d = new Date(`${date}T00:00:00`)
  return `${d.getMonth() + 1}/${d.getDate()} (${WEEKDAYS[d.getDay()]})`
}

export default function PlannerPage() {
  const { data: plan, isPending } = useQuery(plannerQuery)
  const generate = useGeneratePlan()
  const onGenerate = () =>
    generate.mutate(undefined, {
      onSuccess: () => toast.success('7일 계획을 짰어요.'),
      onError: (e) => toast.error(getErrorMessage(e)),
    })

  if (isPending) return <PageLoader />

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold">🗓️ AI 학습 플래너</h1>
          <p className="mt-1 text-sm text-slate-500">
            시험 D-day · 최근 2주 과목별 공부 시간 · 하루 목표 · 복습 카드를 보고 앞으로 7일을 25분 단위로 나눠요.
          </p>
        </div>
        <Button onClick={onGenerate} loading={generate.isPending}>
          {plan ? '다시 짜기' : '계획 짜기'}
        </Button>
      </div>

      {!plan ? (
        <Card className="space-y-3 text-sm text-slate-600">
          <p className="font-semibold text-slate-900">이렇게 짜 드려요</p>
          <ul className="list-disc space-y-1 pl-5">
            <li>시험이 가까운 과목에 시간을 더 주고, 시험 단계에 맞춰 할 일을 바꿔요 (개념 정리 → 문제 풀이 → 기출 → 전날 총정리).</li>
            <li>최근에 덜 한 과목을 먼저 두고, 어제 많이 한 과목은 살짝 줄여 과목을 섞어요.</li>
            <li>복습할 카드가 있으면 매일 15분 복습을 넣어요.</li>
            <li>오늘 블록은 실제 공부 기록과 맞춰 진행 상황을 보여줘요.</li>
          </ul>
          <p className="text-xs text-slate-400">시험 D-day 는 홈의 시험 카드에서, 과목은 집중 모드의 과목 선택에서 추가할 수 있어요.</p>
        </Card>
      ) : (
        <>
          <Card className="flex flex-wrap items-center gap-3">
            <span
              className={clsx(
                'rounded-full px-2 py-0.5 text-xs font-semibold',
                plan.generatedBy === 'AI' ? 'bg-violet-100 text-violet-700' : 'bg-slate-100 text-slate-600',
              )}
            >
              {plan.generatedBy === 'AI' ? '✨ AI 가 다듬음' : '규칙 기반'}
            </span>
            <p className="min-w-0 flex-1 font-semibold">{plan.headline}</p>
            {plan.stale && <span className="text-xs font-semibold text-amber-600">만든 지 일주일이 지났어요 · 다시 짜 보세요</span>}
          </Card>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {plan.days.map((day) => (
              <Card key={day.date} className={clsx('p-4', day.today && 'ring-2 ring-brand-500')}>
                <div className="mb-2 flex items-baseline justify-between">
                  <p className="font-bold">
                    {dayLabel(day.date)} {day.today && <span className="text-xs text-brand-600">오늘</span>}
                  </p>
                  <p className="text-xs text-slate-400 tabular-nums">{day.plannedMinutes}분</p>
                </div>
                <ul className="space-y-2">
                  {day.blocks.map((b, i) => (
                    <PlanBlockRow key={i} block={b} today={day.today} />
                  ))}
                </ul>
              </Card>
            ))}
          </div>
        </>
      )}
    </div>
  )
}
