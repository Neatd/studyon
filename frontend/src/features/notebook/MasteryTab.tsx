import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useGenerateQuiz } from '@/api/mutations'
import { notebookMasteryQuery } from '@/api/queries'
import type { MasteryLevel } from '@/api/types'
import { Button } from '@/components/ui'

const LEVEL: Record<MasteryLevel, { label: string; bar: string; chip: string }> = {
  WEAK: { label: '약점', bar: 'bg-rose-400', chip: 'bg-rose-50 text-rose-700' },
  LEARNING: { label: '익히는 중', bar: 'bg-amber-400', chip: 'bg-amber-50 text-amber-700' },
  MASTERED: { label: '숙련', bar: 'bg-emerald-500', chip: 'bg-emerald-50 text-emerald-700' },
}

/**
 * 개념별 숙련도: 문제집 풀이와 오답 카드 복습으로 개념마다 얼마나 알고 있는지.
 * 가장 약한 개념들로 "약점 집중 문제집"을 바로 만든다.
 */
export function MasteryTab({ notebookId }: { notebookId: number }) {
  const { data, isPending } = useQuery(notebookMasteryQuery(notebookId))
  const generate = useGenerateQuiz(notebookId)
  const navigate = useNavigate()

  if (isPending) return <p className="py-8 text-center text-sm text-slate-400">불러오는 중…</p>
  if (!data || data.concepts.length === 0)
    return (
      <div className="space-y-2 py-6 text-center text-sm text-slate-500">
        <p className="text-3xl">🎯</p>
        <p>문제집을 풀면 개념마다 얼마나 알고 있는지 보여드려요.</p>
        <p className="text-xs text-slate-400">최근 결과일수록 크게 반영하고, 오답 카드 복습 결과도 함께 셉니다.</p>
      </div>
    )

  const focusQuiz = () =>
    generate.mutate(
      { count: 5, difficulty: 'NORMAL', types: ['MULTIPLE_CHOICE', 'TRUE_FALSE', 'SHORT_ANSWER'], focus: data.weakest.join(', ') },
      {
        onSuccess: (quiz) => navigate(`/quizzes/${quiz.id}`),
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    )

  return (
    <div className="space-y-4 text-sm">
      <div className="grid grid-cols-3 gap-2 text-center">
        {(['MASTERED', 'LEARNING', 'WEAK'] as const).map((level) => (
          <div key={level} className={clsx('rounded-lg py-2', LEVEL[level].chip)}>
            <p className="text-lg font-bold tabular-nums">{level === 'MASTERED' ? data.mastered : level === 'LEARNING' ? data.learning : data.weak}</p>
            <p className="text-[11px] font-semibold">{LEVEL[level].label}</p>
          </div>
        ))}
      </div>

      {data.weakest.length > 0 && (
        <div className="space-y-2 rounded-xl bg-violet-50 p-3">
          <p className="text-xs text-violet-800">
            가장 약한 개념: <b>{data.weakest.join(' · ')}</b>
          </p>
          <Button size="sm" className="w-full" loading={generate.isPending} onClick={focusQuiz}>
            🎯 약점 집중 문제집 만들기 (5문제)
          </Button>
        </div>
      )}

      <ul className="space-y-2" aria-label="개념별 숙련도">
        {data.concepts.map((c) => (
          <li key={c.concept}>
            <div className="flex items-center gap-2">
              <span className="min-w-0 flex-1 truncate font-medium" title={c.concept}>
                {c.concept}
              </span>
              <span className={clsx('rounded-full px-1.5 py-0.5 text-[10px] font-semibold', LEVEL[c.level].chip)}>{LEVEL[c.level].label}</span>
              <span className="w-9 text-right text-xs text-slate-500 tabular-nums">{c.percent}%</span>
            </div>
            <div className="mt-1 flex items-center gap-2">
              <span className="h-1.5 flex-1 overflow-hidden rounded-full bg-slate-100">
                <span className={clsx('block h-full rounded-full', LEVEL[c.level].bar)} style={{ width: `${c.percent}%` }} />
              </span>
              <span className="text-[10px] text-slate-400 tabular-nums">
                {c.correct}/{c.observations}
              </span>
            </div>
          </li>
        ))}
      </ul>
    </div>
  )
}
