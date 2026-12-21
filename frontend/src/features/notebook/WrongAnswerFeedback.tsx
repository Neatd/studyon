import { useMutation } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { api, getErrorMessage } from '@/api/client'
import type { AnswerFeedback } from '@/api/types'
import { Button } from '@/components/ui'
import { GeneratedBadge } from './GeneratedBadge'

/** 오답 카드 아래: "왜 틀렸을까?" → 헷갈린 지점 · 정답 이유 · 구분 요령 · 같은 개념 연습 문제 */
export function WrongAnswerFeedback({ quizId, attemptId, questionId }: { quizId: number; attemptId: number; questionId: number }) {
  const explain = useMutation({
    mutationFn: async () =>
      (await api.post<AnswerFeedback>(`/quizzes/${quizId}/attempts/${attemptId}/questions/${questionId}/feedback`, null, { timeout: 90_000 }))
        .data,
  })

  if (!explain.data) {
    return (
      <div>
        <Button size="sm" variant="secondary" loading={explain.isPending} onClick={() => explain.mutate()}>
          🔍 왜 틀렸을까?
        </Button>
        {explain.isError && <p className="mt-1 text-xs text-rose-600">{getErrorMessage(explain.error)}</p>}
      </div>
    )
  }
  const f = explain.data
  return (
    <div className="space-y-2 rounded-xl bg-violet-50 p-3 text-sm" aria-label="오답 분석">
      <div className="flex items-center gap-2">
        <span className="font-semibold text-violet-800">🔍 오답 분석</span>
        <GeneratedBadge by={f.generatedBy} />
      </div>
      <p className="text-slate-700">{f.diagnosis}</p>
      {f.explanation && <p className="text-slate-600">✅ {f.explanation}</p>}
      {f.tip && <p className="font-medium text-violet-800">💡 {f.tip}</p>}
      {f.practice && <PracticeQuestionCard practice={f.practice} />}
    </div>
  )
}

function PracticeQuestionCard({ practice }: { practice: NonNullable<AnswerFeedback['practice']> }) {
  const [picked, setPicked] = useState<string | null>(null)
  const choices = practice.choices.length > 0 ? practice.choices : ['O', 'X']
  return (
    <div className="mt-1 space-y-2 rounded-lg bg-white p-3 ring-1 ring-violet-100">
      <p className="text-xs font-semibold text-violet-700">✍️ 같은 개념 한 문제 더</p>
      <p className="whitespace-pre-wrap">{practice.question}</p>
      <div className={clsx('grid gap-1.5', practice.type === 'TRUE_FALSE' ? 'grid-cols-2' : 'grid-cols-1')}>
        {choices.map((c) => {
          const state = picked === null ? 'idle' : c === practice.answer ? 'answer' : c === picked ? 'wrong' : 'idle'
          return (
            <button
              key={c}
              type="button"
              disabled={picked !== null}
              onClick={() => setPicked(c)}
              className={clsx(
                'rounded-lg border px-3 py-1.5 text-left text-sm transition',
                state === 'answer' && 'border-emerald-300 bg-emerald-50 font-semibold text-emerald-700',
                state === 'wrong' && 'border-rose-300 bg-rose-50 text-rose-700 line-through',
                state === 'idle' && 'border-slate-200 hover:border-violet-300',
              )}
            >
              {c}
            </button>
          )
        })}
      </div>
      {picked !== null && (
        <p className={clsx('text-sm', picked === practice.answer ? 'text-emerald-700' : 'text-rose-700')}>
          {picked === practice.answer ? '맞았어요! 이번엔 확실히 잡았네요 👏' : `정답은 '${practice.answer}'예요.`}
          {practice.explanation && <span className="mt-1 block text-slate-500">{practice.explanation}</span>}
        </p>
      )}
    </div>
  )
}
