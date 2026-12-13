import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useShareQuiz, useUnshareQuiz } from '@/api/mutations'
import { quizSharesQuery } from '@/api/queries'
import { Button, Input, LinkButton } from '@/components/ui'

/** 문제집을 내가 가입한 스터디에 공유/해제 (노트북 스튜디오의 문제집 목록에서 펼침) */
export function ShareQuizPanel({ quizId }: { quizId: number }) {
  const { data: targets, isPending } = useQuery(quizSharesQuery(quizId))
  const share = useShareQuiz(quizId)
  const unshare = useUnshareQuiz()
  const [message, setMessage] = useState('')

  if (isPending) return <p className="px-2 py-2 text-xs text-slate-400">스터디 목록을 불러오는 중…</p>
  if (!targets?.length)
    return (
      <div className="space-y-2 rounded-lg bg-slate-50 px-3 py-3 text-xs text-slate-500">
        <p>가입한 스터디가 없어요. 스터디에 들어가면 문제집을 함께 풀 수 있어요.</p>
        <LinkButton to="/studies" size="sm" variant="secondary">
          스터디 찾기
        </LinkButton>
      </div>
    )

  return (
    <div className="space-y-2 rounded-lg bg-slate-50 px-3 py-3 text-xs">
      <p className="text-slate-500">
        공유하면 스터디원이 문제·정답·해설과 근거 구절을 볼 수 있고, <b>첫 도전 점수</b>로 순위를 비교해요.
      </p>
      <Input
        className="py-1.5 text-xs"
        placeholder="한마디 (선택) 예: 이번 주 시험 범위예요"
        maxLength={200}
        value={message}
        onChange={(e) => setMessage(e.target.value)}
        aria-label="공유 메시지"
      />
      <ul className="space-y-1">
        {targets.map((t) => (
          <li key={t.studyId} className="flex items-center gap-2">
            <span className="min-w-0 flex-1 truncate font-medium text-slate-700">{t.studyName}</span>
            {t.shared ? (
              <Button
                size="sm"
                variant="ghost"
                loading={unshare.isPending && unshare.variables?.studyId === t.studyId}
                onClick={() =>
                  unshare.mutate(
                    { studyId: t.studyId, quizId },
                    {
                      onSuccess: () => toast.success('공유를 해제했어요.'),
                      onError: (e) => toast.error(getErrorMessage(e)),
                    },
                  )
                }
              >
                ✓ 공유됨 · 해제
              </Button>
            ) : (
              <Button
                size="sm"
                variant="secondary"
                loading={share.isPending && share.variables?.studyId === t.studyId}
                onClick={() =>
                  share.mutate(
                    {
                      studyId: t.studyId,
                      message: message.trim() || undefined,
                    },
                    {
                      onSuccess: () => toast.success(`'${t.studyName}'에 공유했어요. 스터디원에게 알림이 갔어요.`),
                      onError: (e) => toast.error(getErrorMessage(e)),
                    },
                  )
                }
              >
                공유
              </Button>
            )}
          </li>
        ))}
      </ul>
    </div>
  )
}
