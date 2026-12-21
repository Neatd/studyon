import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { useParams, useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useSubmitQuiz } from '@/api/mutations'
import { quizQuery } from '@/api/queries'
import type { AttemptResult, QuizQuestion } from '@/api/types'
import { Button, Card, EmptyState, Input, LinkButton, PageLoader } from '@/components/ui'
import { GeneratedBadge } from '@/features/notebook/GeneratedBadge'
import { WrongAnswerFeedback } from '@/features/notebook/WrongAnswerFeedback'
import { QuizLeaderboardCard } from '@/features/studyquiz/QuizLeaderboardCard'

const DIFFICULTY = { EASY: '쉬움', NORMAL: '보통', HARD: '어려움' } as const

/** 문제 풀기 → 채점 결과(정답·해설·근거) */
export default function QuizPage() {
  const id = Number(useParams().id)
  // 스터디에서 함께 푸는 중이면 ?study=스터디ID → 순위 카드
  const studyParam = Number(useSearchParams()[0].get('study'))
  const studyId = Number.isInteger(studyParam) && studyParam > 0 ? studyParam : null
  const { data: quiz, isPending, isError } = useQuery(quizQuery(id))
  const submit = useSubmitQuiz(id)
  const [answers, setAnswers] = useState<Record<number, string>>({})
  const [result, setResult] = useState<AttemptResult | null>(null)

  if (isPending) return <PageLoader />
  if (isError || !quiz)
    return (
      <EmptyState
        title="문제집을 찾을 수 없어요"
        description={studyId ? '공유가 해제됐거나, 스터디에서 나갔을 수 있어요.' : undefined}
        action={<LinkButton to={studyId ? `/studies/${studyId}` : '/notebooks'}>{studyId ? '스터디로' : '노트북으로'}</LinkButton>}
      />
    )

  const answered = quiz.questions.filter((q) => answers[q.id]?.trim()).length
  const onSubmit = () => {
    if (answered < quiz.questions.length && !window.confirm(`${quiz.questions.length - answered}문제를 안 풀었어요. 제출할까요?`)) return
    submit.mutate(answers, {
      onSuccess: (r) => {
        setResult(r)
        window.scrollTo({ top: 0, behavior: 'smooth' })
      },
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }
  const retry = () => {
    setAnswers({})
    setResult(null)
  }

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <div>
        {studyId ? (
          <LinkButton to={`/studies/${studyId}`} variant="ghost" size="sm">
            ← 스터디
          </LinkButton>
        ) : (
          quiz.mine && (
            <LinkButton to={`/notebooks/${quiz.notebookId}`} variant="ghost" size="sm">
              ← 노트북
            </LinkButton>
          )
        )}
        <h1 className="mt-2 text-2xl font-bold">{quiz.title}</h1>
        <div className="mt-1 flex items-center gap-2 text-sm text-slate-500">
          {quiz.questions.length}문제 · {DIFFICULTY[quiz.difficulty]} <GeneratedBadge by={quiz.generatedBy} />
        </div>
      </div>

      {result && <ResultSummary result={result} onRetry={retry} />}
      {studyId && <QuizLeaderboardCard studyId={studyId} quizId={quiz.id} />}

      {result
        ? result.results.map((r) => (
            <Card key={r.questionId} className={clsx('space-y-3 border-l-4', r.correct ? 'border-l-emerald-400' : 'border-l-rose-400')}>
              <p className="font-semibold whitespace-pre-wrap">
                {r.seq}. {r.question}
              </p>
              {r.choices.length > 0 && r.type === 'MULTIPLE_CHOICE' && (
                <ul className="space-y-1 text-sm">
                  {r.choices.map((c) => (
                    <li
                      key={c}
                      className={clsx(
                        'rounded-lg px-3 py-1.5',
                        c === r.correctAnswer ? 'bg-emerald-50 font-semibold text-emerald-700' : c === r.yourAnswer ? 'bg-rose-50 text-rose-700 line-through' : 'text-slate-500',
                      )}
                    >
                      {c}
                    </li>
                  ))}
                </ul>
              )}
              <p className="text-sm">
                {r.correct ? '⭕ 정답' : '❌ 오답'} · 내 답 <b>{r.yourAnswer || '(빈칸)'}</b>
                {!r.correct && (
                  <>
                    {' '}
                    · 정답 <b className="text-emerald-700">{r.correctAnswer}</b>
                  </>
                )}
              </p>
              {r.explanation && <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-600">💡 {r.explanation}</p>}
              {!r.correct && <WrongAnswerFeedback quizId={quiz.id} attemptId={result.attemptId} questionId={r.questionId} />}
              {r.source && (
                <details className="text-xs text-slate-500">
                  <summary className="cursor-pointer">
                    근거: {r.source.sourceTitle} {r.source.page}
                  </summary>
                  <p className="mt-1 leading-relaxed whitespace-pre-wrap">{r.source.excerpt}</p>
                </details>
              )}
            </Card>
          ))
        : quiz.questions.map((q) => (
            <QuestionCard key={q.id} question={q} value={answers[q.id] ?? ''} onChange={(v) => setAnswers((a) => ({ ...a, [q.id]: v }))} />
          ))}

      {!result && (
        <div className="sticky bottom-4 flex items-center justify-between rounded-2xl bg-white/90 p-3 shadow-lg ring-1 ring-slate-200 backdrop-blur">
          <span className="text-sm text-slate-500">
            {answered} / {quiz.questions.length} 풀었어요
          </span>
          <Button onClick={onSubmit} loading={submit.isPending}>
            채점하기
          </Button>
        </div>
      )}
    </div>
  )
}

function QuestionCard({ question: q, value, onChange }: { question: QuizQuestion; value: string; onChange: (v: string) => void }) {
  return (
    <Card className="space-y-3">
      <p className="font-semibold whitespace-pre-wrap">
        {q.seq}. {q.question}
      </p>
      {q.type === 'SHORT_ANSWER' ? (
        <Input placeholder="답을 입력하세요" value={value} onChange={(e) => onChange(e.target.value)} aria-label={`${q.seq}번 답`} maxLength={100} />
      ) : (
        <div className={clsx('grid gap-2', q.type === 'TRUE_FALSE' ? 'grid-cols-2' : '')}>
          {q.choices.map((c, i) => (
            <label
              key={c}
              className={clsx(
                'flex cursor-pointer items-center gap-2 rounded-xl px-3 py-2 text-sm ring-1 transition',
                value === c ? 'bg-brand-50 ring-brand-500' : 'ring-slate-200 hover:bg-slate-50',
                q.type === 'TRUE_FALSE' && 'justify-center text-lg font-bold',
              )}
            >
              <input type="radio" name={`q-${q.id}`} className="sr-only" checked={value === c} onChange={() => onChange(c)} />
              {q.type === 'MULTIPLE_CHOICE' && <span className="text-slate-400">{i + 1}</span>}
              {c}
            </label>
          ))}
        </div>
      )}
    </Card>
  )
}

function ResultSummary({ result, onRetry }: { result: AttemptResult; onRetry: () => void }) {
  return (
    <Card className="flex flex-wrap items-center gap-4 bg-gradient-to-br from-brand-50 to-white">
      <div className="text-center">
        <p className={clsx('text-4xl font-black', result.percent >= 80 ? 'text-emerald-600' : result.percent >= 50 ? 'text-brand-700' : 'text-rose-600')}>
          {result.percent}점
        </p>
        <p className="text-xs text-slate-500">
          {result.score} / {result.total} 정답
        </p>
      </div>
      <div className="min-w-0 flex-1 text-sm text-slate-600">
        {result.newFlashcards > 0 ? (
          <p>틀린 문제 {result.newFlashcards}개를 오답 카드로 만들었어요. 내일부터 간격을 두고 다시 보여드릴게요.</p>
        ) : result.score === result.total ? (
          <p>모두 맞혔어요! 🎉</p>
        ) : (
          <p>틀린 문제는 이미 오답 카드에 있어요. 오늘 다시 복습해 보세요.</p>
        )}
      </div>
      <div className="flex gap-2">
        <Button variant="secondary" onClick={onRetry}>
          다시 풀기
        </Button>
        {result.score < result.total && <LinkButton to="/review">오답 복습</LinkButton>}
      </div>
    </Card>
  )
}
