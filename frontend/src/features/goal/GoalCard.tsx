import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useUpdateGoal } from '@/api/mutations'
import { goalStatusQuery } from '@/api/queries'
import type { GoalStatus } from '@/api/types'
import { Card, Select } from '@/components/ui'
import { formatDuration } from '@/lib/format'

const GOAL_OPTIONS = [30, 60, 90, 120, 180, 240, 300, 360, 480]

/** 오늘 목표 달성률 + 연속 학습일 + 최근 12주 잔디 */
export function GoalCard() {
  const { data } = useQuery(goalStatusQuery)
  const updateGoal = useUpdateGoal()

  if (!data) return null

  const percent = Math.min(100, data.todayGoalPercent)
  const options = GOAL_OPTIONS.includes(data.dailyGoalMinutes)
    ? GOAL_OPTIONS
    : [...GOAL_OPTIONS, data.dailyGoalMinutes].sort((a, b) => a - b)

  const onChangeGoal = (minutes: number) =>
    updateGoal.mutate(minutes, {
      onSuccess: () => toast.success(`하루 목표를 ${formatDuration(minutes * 60)}으로 바꿨어요.`),
      onError: (e) => toast.error(getErrorMessage(e)),
    })

  return (
    <Card className="grid gap-6 lg:grid-cols-[260px_1fr]">
      <div>
        <div className="flex items-center justify-between">
          <p className="text-sm font-semibold text-slate-700">오늘의 목표</p>
          <Select
            className="w-auto py-1 text-xs"
            value={data.dailyGoalMinutes}
            onChange={(e) => onChangeGoal(Number(e.target.value))}
            disabled={updateGoal.isPending}
            aria-label="하루 목표 시간"
          >
            {options.map((m) => (
              <option key={m} value={m}>
                {formatDuration(m * 60)}
              </option>
            ))}
          </Select>
        </div>
        <p className="mt-3 text-3xl font-bold text-slate-900">
          {data.todayGoalPercent}
          <span className="text-lg">%</span>
        </p>
        <div className="mt-2 h-2.5 overflow-hidden rounded-full bg-slate-100">
          <div
            className={clsx('h-full rounded-full transition-all', percent >= 100 ? 'bg-emerald-500' : 'bg-brand-500')}
            style={{ width: `${percent}%` }}
          />
        </div>
        <p className="mt-1.5 text-xs text-slate-500">
          {formatDuration(data.todayFocusSeconds)} / {formatDuration(data.dailyGoalMinutes * 60)}
          {percent >= 100 && ' · 목표 달성! 🎉'}
        </p>

        <div className="mt-5 grid grid-cols-3 gap-2 text-center">
          <Stat label="연속 학습" value={`🔥 ${data.currentStreak}일`} />
          <Stat label="최장 연속" value={`${data.longestStreak}일`} />
          <Stat label="7일 중 달성" value={`${data.goalAchievedDaysThisWeek}일`} />
        </div>
      </div>
      <Heatmap days={data.heatmap} />
    </Card>
  )
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-xl bg-slate-50 px-2 py-2">
      <p className="text-[11px] text-slate-500">{label}</p>
      <p className="mt-0.5 text-sm font-bold text-slate-800">{value}</p>
    </div>
  )
}

const LEVEL_COLORS = ['bg-slate-100', 'bg-brand-100', 'bg-brand-300', 'bg-brand-500', 'bg-emerald-500']

/** GitHub 잔디처럼 12주 × 7일. 세로줄 하나가 한 주(일~토) */
function Heatmap({ days }: { days: GoalStatus['heatmap'] }) {
  if (days.length === 0) return null
  // 첫 날의 요일만큼 앞을 비워서 행이 요일에 맞도록 정렬
  const [y, m, d] = days[0].date.split('-').map(Number)
  const offset = new Date(y, m - 1, d).getDay()
  const cells: (GoalStatus['heatmap'][number] | null)[] = [...Array<null>(offset).fill(null), ...days]
  const weeks: (typeof cells)[] = []
  for (let i = 0; i < cells.length; i += 7) weeks.push(cells.slice(i, i + 7))

  return (
    <div className="min-w-0">
      <p className="text-sm font-semibold text-slate-700">최근 12주</p>
      <div className="mt-3 flex gap-1 overflow-x-auto pb-1">
        {weeks.map((week, wi) => (
          <div key={wi} className="flex flex-col gap-1">
            {week.map((day, di) =>
              day ? (
                <div
                  key={day.date}
                  title={`${day.date} · ${formatDuration(day.focusSeconds)}`}
                  className={clsx('size-3.5 rounded-[3px]', LEVEL_COLORS[day.level])}
                />
              ) : (
                <div key={`empty-${di}`} className="size-3.5" />
              ),
            )}
          </div>
        ))}
      </div>
      <div className="mt-2 flex items-center justify-end gap-1 text-[11px] text-slate-400">
        적음
        {LEVEL_COLORS.map((c) => (
          <span key={c} className={clsx('size-3 rounded-[3px]', c)} />
        ))}
        목표 달성
      </div>
    </div>
  )
}
