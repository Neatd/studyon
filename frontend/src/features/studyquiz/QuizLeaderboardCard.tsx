import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { quizLeaderboardQuery } from '@/api/queries'
import { Card } from '@/components/ui'

const MEDALS = ['🥇', '🥈', '🥉']

/** 함께 푼 순위 (첫 도전 점수) + 직접 푼 뒤에는 문제별 정답률 */
export function QuizLeaderboardCard({ studyId, quizId }: { studyId: number; quizId: number }) {
  const { data: board, isError } = useQuery(quizLeaderboardQuery(studyId, quizId))
  if (isError || !board) return null

  const hardest = [...board.questions]
    .filter((q) => q.solvedCount > 0)
    .sort((a, b) => a.correctPercent - b.correctPercent)
    .slice(0, 3)

  return (
    <section aria-label="스터디 순위">
      <Card className="space-y-4">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 className="font-bold">🏆 {board.studyName} 순위</h2>
          <p className="text-xs text-slate-500">
            {board.ranking.length}/{board.memberCount}명 풀었어요
            {board.averagePercent !== null && ` · 평균 ${board.averagePercent}점`} · 첫 도전 점수 기준
          </p>
        </div>

        {board.ranking.length === 0 ? (
          <p className="text-sm text-slate-500">아직 아무도 안 풀었어요. 첫 번째로 풀어 보세요!</p>
        ) : (
          <ol className="space-y-1">
            {board.ranking.map((r) => (
              <li
                key={r.memberId}
                className={clsx('flex items-center gap-3 rounded-lg px-3 py-2 text-sm', r.me ? 'bg-brand-50 ring-1 ring-brand-200' : 'bg-slate-50')}
              >
                <span className="w-7 text-center font-bold text-slate-500">{MEDALS[r.rank - 1] ?? r.rank}</span>
                <span className="min-w-0 flex-1 truncate font-medium">
                  {r.nickname}
                  {r.me && <span className="ml-1 text-xs text-brand-600">(나)</span>}
                </span>
                <span className="text-xs text-slate-400">{r.attempts > 1 && `${r.attempts}회 · 최고 ${r.bestPercent}점`}</span>
                <span className={clsx('w-12 text-right font-bold tabular-nums', r.firstPercent >= 80 ? 'text-emerald-600' : 'text-slate-700')}>
                  {r.firstPercent}점
                </span>
              </li>
            ))}
          </ol>
        )}

        {board.solved && hardest.length > 0 && (
          <div className="border-t border-slate-100 pt-3">
            <p className="mb-2 text-sm font-semibold">스터디원이 많이 틀린 문제</p>
            <ul className="space-y-1.5 text-sm">
              {hardest.map((q) => (
                <li key={q.questionId} className="flex items-center gap-3">
                  <span className="min-w-0 flex-1 truncate text-slate-600">
                    {q.seq}. {q.question}
                  </span>
                  <span className="h-1.5 w-20 overflow-hidden rounded-full bg-slate-100">
                    <span className="block h-full rounded-full bg-emerald-400" style={{ width: `${q.correctPercent}%` }} />
                  </span>
                  <span className="w-16 text-right text-xs text-slate-500 tabular-nums">정답률 {q.correctPercent}%</span>
                </li>
              ))}
            </ul>
          </div>
        )}
        {!board.solved && board.ranking.length > 0 && (
          <p className="text-xs text-slate-400">직접 풀고 나면 스터디원이 많이 틀린 문제를 볼 수 있어요.</p>
        )}
      </Card>
    </section>
  )
}
