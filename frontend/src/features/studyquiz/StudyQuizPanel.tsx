import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { Link } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useUnshareQuiz } from '@/api/mutations'
import { studyQuizzesQuery } from '@/api/queries'
import type { StudyDetail } from '@/api/types'
import { Button, Card, EmptyState, LinkButton, PageLoader } from '@/components/ui'
import { formatDateTime } from '@/lib/format'

const DIFFICULTY = { EASY: '쉬움', NORMAL: '보통', HARD: '어려움' } as const

/** 스터디 상세의 "함께 푸는 문제집" 탭 */
export function StudyQuizPanel({ study }: { study: StudyDetail }) {
  const { data: quizzes = [], isPending } = useQuery(studyQuizzesQuery(study.id))
  const unshare = useUnshareQuiz()

  if (isPending) return <PageLoader />
  if (quizzes.length === 0)
    return (
      <EmptyState
        title="아직 공유된 문제집이 없어요"
        description="AI 노트북에서 자료로 문제집을 만들고 '스터디에 공유'를 누르면, 스터디원과 같은 문제를 풀고 순위를 비교할 수 있어요."
        action={<LinkButton to="/notebooks">AI 노트북으로</LinkButton>}
      />
    )

  return (
    <div className="space-y-3">
      {quizzes.map((q) => (
        <Card key={q.quizId} className="flex flex-wrap items-center gap-4 p-4">
          <div className="min-w-0 flex-1">
            <Link to={`/quizzes/${q.quizId}?study=${study.id}`} className="font-semibold text-slate-900 hover:text-brand-700">
              {q.title}
            </Link>
            <p className="mt-0.5 text-xs text-slate-400">
              {q.questionCount}문제 · {DIFFICULTY[q.difficulty]} · {q.sharedByNickname} · {formatDateTime(q.sharedAt)}
            </p>
            {q.message && <p className="mt-1.5 text-sm text-slate-600">💬 {q.message}</p>}
            <div className="mt-2 flex items-center gap-2 text-xs text-slate-500">
              <span className="h-1.5 w-24 overflow-hidden rounded-full bg-slate-100">
                <span
                  className="block h-full rounded-full bg-brand-500"
                  style={{
                    width: `${(q.solvedMembers / Math.max(1, q.memberCount)) * 100}%`,
                  }}
                />
              </span>
              {q.solvedMembers}/{q.memberCount}명 풀었어요
              {q.averagePercent !== null && ` · 평균 ${q.averagePercent}점`}
            </div>
          </div>
          <div className="flex items-center gap-2">
            {q.myFirstPercent !== null ? (
              <span className={clsx('text-sm font-bold', q.myFirstPercent >= 80 ? 'text-emerald-600' : 'text-slate-600')}>
                내 점수 {q.myFirstPercent}점{q.myBestPercent !== null && q.myBestPercent > q.myFirstPercent && ` (최고 ${q.myBestPercent})`}
              </span>
            ) : null}
            <LinkButton to={`/quizzes/${q.quizId}?study=${study.id}`} size="sm" variant={q.myFirstPercent === null ? 'primary' : 'secondary'}>
              {q.myFirstPercent === null ? '풀기' : '순위 보기'}
            </LinkButton>
            {q.canUnshare && (
              <Button
                size="sm"
                variant="ghost"
                onClick={() => {
                  if (!window.confirm('공유를 해제할까요? 스터디원은 이 문제집을 더 이상 열 수 없어요.')) return
                  unshare.mutate(
                    { studyId: study.id, quizId: q.quizId },
                    {
                      onSuccess: () => toast.success('공유를 해제했어요.'),
                      onError: (e) => toast.error(getErrorMessage(e)),
                    },
                  )
                }}
              >
                해제
              </Button>
            )}
          </div>
        </Card>
      ))}
    </div>
  )
}
