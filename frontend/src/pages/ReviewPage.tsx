import { useQuery } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useReviewCard } from '@/api/mutations'
import { cardStatsQuery, dueCardsQuery } from '@/api/queries'
import type { Flashcard, ReviewGrade } from '@/api/types'
import { Card, LinkButton, PageLoader } from '@/components/ui'

const GRADES: { grade: ReviewGrade; label: string; hint: string; key: string; className: string }[] = [
  { grade: 'AGAIN', label: '다시', hint: '10분 뒤', key: '1', className: 'bg-rose-500 hover:bg-rose-600' },
  { grade: 'HARD', label: '어려움', hint: '조금 뒤', key: '2', className: 'bg-amber-500 hover:bg-amber-600' },
  { grade: 'GOOD', label: '알맞음', hint: '며칠 뒤', key: '3', className: 'bg-emerald-500 hover:bg-emerald-600' },
  { grade: 'EASY', label: '쉬움', hint: '오래 뒤', key: '4', className: 'bg-sky-500 hover:bg-sky-600' },
]

const ORIGIN = { AI: '✨ AI 카드', OFFLINE: '자료 카드', WRONG: '❌ 오답', MANUAL: '내 카드' } as const

/** 간격 반복 복습: 앞면 → 뒤집기(Space) → 1~4 로 평가 */
export default function ReviewPage() {
  const [params] = useSearchParams()
  const notebookId = params.get('notebook') ? Number(params.get('notebook')) : undefined
  const { data: due, isPending } = useQuery({ ...dueCardsQuery(notebookId), refetchOnWindowFocus: false })
  const { data: stats } = useQuery(cardStatsQuery)
  const review = useReviewCard()
  const [queue, setQueue] = useState<Flashcard[] | null>(null)
  const [flipped, setFlipped] = useState(false)
  const [done, setDone] = useState(0)

  // 처음 받은 목록으로 세션을 시작한다 (복습 중 목록이 다시 불려와도 순서가 흔들리지 않게)
  const cards = useMemo(() => queue ?? due ?? [], [queue, due])
  const current = cards[0]

  const grade = useCallback(
    (g: ReviewGrade) => {
      if (!current || review.isPending) return
      review.mutate(
        { id: current.id, grade: g },
        {
          onSuccess: () => {
            const rest = cards.slice(1)
            // "다시"는 이번 세션 끝에 한 번 더
            setQueue(g === 'AGAIN' ? [...rest, current] : rest)
            setFlipped(false)
            setDone((d) => d + 1)
          },
          onError: (e) => toast.error(getErrorMessage(e)),
        },
      )
    },
    [cards, current, review],
  )

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) return
      if (e.code === 'Space') {
        e.preventDefault()
        setFlipped(true)
      } else if (flipped) {
        const g = GRADES.find((x) => x.key === e.key)
        if (g) grade(g.grade)
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [flipped, grade])

  if (isPending) return <PageLoader />

  return (
    <div className="mx-auto max-w-2xl space-y-5">
      <div className="flex items-end justify-between">
        <div>
          <h1 className="text-2xl font-bold">복습</h1>
          <p className="text-sm text-slate-500">
            오늘 {stats?.reviewedToday ?? 0}장 복습 · 기억률 {stats?.accuracyToday ?? 0}%
          </p>
        </div>
        <span className="text-sm font-semibold text-brand-700">남은 카드 {cards.length}</span>
      </div>

      {!current ? (
        <Card className="space-y-3 py-14 text-center">
          <p className="text-4xl">🎉</p>
          <p className="text-lg font-bold">{done > 0 ? `${done}장 복습 완료!` : '지금 복습할 카드가 없어요'}</p>
          <p className="text-sm text-slate-500">다음 카드는 기억이 흐려질 즈음 다시 보여드릴게요.</p>
          <LinkButton to="/notebooks" variant="secondary">
            노트북으로
          </LinkButton>
        </Card>
      ) : (
        <>
          <button
            type="button"
            onClick={() => setFlipped(true)}
            className="block min-h-72 w-full rounded-3xl bg-white p-8 text-left shadow-sm ring-1 ring-slate-200 transition hover:shadow-md"
            aria-label={flipped ? '카드 뒷면' : '카드 앞면, 눌러서 뒤집기'}
          >
            <p className="text-xs font-semibold text-slate-400">{ORIGIN[current.origin]}</p>
            <p className="mt-4 text-lg font-semibold whitespace-pre-wrap">{current.front}</p>
            {flipped ? (
              <p className="mt-6 border-t border-dashed border-slate-200 pt-6 leading-relaxed whitespace-pre-wrap text-slate-700">{current.back}</p>
            ) : (
              <p className="mt-10 text-center text-sm text-slate-400">눌러서 정답 보기 (Space)</p>
            )}
          </button>
          {flipped && (
            <div className="grid grid-cols-4 gap-2">
              {GRADES.map((g) => (
                <button
                  key={g.grade}
                  type="button"
                  className={`flex flex-col items-center rounded-xl py-3 text-sm font-semibold text-white transition disabled:opacity-50 ${g.className}`}
                  onClick={() => grade(g.grade)}
                  disabled={review.isPending}
                >
                  <span>{g.label}</span>
                  <span className="text-[10px] font-normal opacity-80">
                    {g.hint} · {g.key}
                  </span>
                </button>
              ))}
            </div>
          )}
        </>
      )}
    </div>
  )
}
