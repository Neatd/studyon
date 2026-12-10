import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useWeeklyGoal } from '@/api/mutations'
import { studyBoardQuery } from '@/api/queries'
import type { StudyDetail } from '@/api/types'
import { Card, Select } from '@/components/ui'
import { formatDateTime, formatDuration } from '@/lib/format'

const GOAL_OPTIONS = [5, 7, 10, 14, 20, 30, 40] // 시간
const MEDALS = ['🥇', '🥈', '🥉']

/** 스터디 진행 현황판: 이번 주 멤버별 공부 시간 · 주간 목표 달성률 · 지금 공부 중 */
export function StudyBoardPanel({ study }: { study: StudyDetail }) {
  const { data: board, isPending } = useQuery(studyBoardQuery(study.id))
  const weeklyGoal = useWeeklyGoal(study.id)
  const isLeader = study.myRole === 'LEADER'

  if (isPending || !board) return <Card className="py-10 text-center text-sm text-slate-400">불러오는 중…</Card>

  const onChangeGoal = (value: string) =>
    weeklyGoal.mutate(value ? Number(value) * 60 : null, {
      onSuccess: () => toast.success(value ? `주간 목표를 ${value}시간으로 정했어요.` : '주간 목표를 없앴어요.'),
      onError: (e) => toast.error(getErrorMessage(e)),
    })

  return (
    <div className="space-y-4">
      <Card className="grid gap-4 sm:grid-cols-4">
        <Stat label="이번 주" value={`${board.weekStart.slice(5).replace('-', '/')} ~ ${board.weekEnd.slice(5).replace('-', '/')}`} />
        <Stat label="스터디 전체 공부" value={formatDuration(board.totalWeekSeconds)} />
        <Stat
          label="주간 목표 달성"
          value={board.weeklyGoalMinutes ? `${board.achievedMembers} / ${board.members.length}명` : '목표 없음'}
        />
        <div>
          <p className="text-xs text-slate-500">1인 주간 목표</p>
          {isLeader ? (
            <Select
              className="mt-1 py-1 text-sm"
              value={board.weeklyGoalMinutes ? board.weeklyGoalMinutes / 60 : ''}
              onChange={(e) => onChangeGoal(e.target.value)}
              disabled={weeklyGoal.isPending}
              aria-label="주간 목표"
            >
              <option value="">없음</option>
              {GOAL_OPTIONS.map((h) => (
                <option key={h} value={h}>
                  {h}시간
                </option>
              ))}
            </Select>
          ) : (
            <p className="mt-1 text-lg font-bold">{board.weeklyGoalMinutes ? formatDuration(board.weeklyGoalMinutes * 60) : '없음'}</p>
          )}
        </div>
      </Card>

      <Card className="divide-y divide-slate-100 p-0">
        {board.members.map((m, i) => {
          const percent = Math.min(100, m.goalPercent ?? 0)
          return (
            <div key={m.memberId} className="flex items-center gap-4 px-5 py-3.5">
              <span className="w-6 text-center text-lg">{m.weekSeconds > 0 ? (MEDALS[i] ?? <span className="text-sm text-slate-400">{i + 1}</span>) : ''}</span>
              <div className="min-w-0 flex-1">
                <div className="flex items-center gap-2">
                  <span className="truncate font-semibold">{m.nickname}</span>
                  {m.role === 'LEADER' && <span className="text-xs text-amber-600">스터디장</span>}
                  {m.studyingNow && (
                    <span className="flex items-center gap-1 text-xs font-semibold text-emerald-600">
                      <span className="size-1.5 rounded-full bg-emerald-500" />
                      공부 중
                    </span>
                  )}
                </div>
                {board.weeklyGoalMinutes && (
                  <div className="mt-1.5 h-1.5 overflow-hidden rounded-full bg-slate-100">
                    <div
                      className={clsx('h-full rounded-full', percent >= 100 ? 'bg-emerald-500' : 'bg-brand-500')}
                      style={{ width: `${percent}%` }}
                    />
                  </div>
                )}
                <p className="mt-1 text-xs text-slate-400">
                  오늘 {formatDuration(m.todaySeconds)}
                  {m.lastStudiedAt && ` · 마지막 ${formatDateTime(m.lastStudiedAt)}`}
                </p>
              </div>
              <div className="text-right">
                <p className="font-bold tabular-nums">{formatDuration(m.weekSeconds)}</p>
                {m.goalPercent !== null && (
                  <p className={clsx('text-xs font-semibold', m.goalPercent >= 100 ? 'text-emerald-600' : 'text-slate-400')}>
                    {m.goalPercent >= 100 ? '달성 ✓' : `${m.goalPercent}%`}
                  </p>
                )}
              </div>
            </div>
          )
        })}
      </Card>
      <p className="text-center text-xs text-slate-400">개인 집중 모드와 스터디방에서 공부한 시간을 모두 합쳐요. 1분마다 갱신돼요.</p>
    </div>
  )
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <p className="text-xs text-slate-500">{label}</p>
      <p className="mt-1 text-lg font-bold">{value}</p>
    </div>
  )
}
