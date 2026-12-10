import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useDeleteSubject } from '@/api/mutations'
import { subjectsQuery, subjectStatsQuery } from '@/api/queries'
import { Button, Card } from '@/components/ui'
import { formatDuration } from '@/lib/format'

const PERIODS = [7, 30] as const

/** 최근 7일/30일 과목별 공부 시간 (막대 + 목록) */
export function SubjectStatsCard() {
  const [days, setDays] = useState<(typeof PERIODS)[number]>(7)
  const [managing, setManaging] = useState(false)
  const { data } = useQuery(subjectStatsQuery(days))
  const subjects = useQuery(subjectsQuery)
  const remove = useDeleteSubject()

  const onDelete = (id: number, name: string) => {
    if (!window.confirm(`'${name}' 과목을 지울까요? 공부 기록은 '과목 없음'으로 남아요.`)) return
    remove.mutate(id, {
      onSuccess: () => toast.success('과목을 지웠어요.'),
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }

  return (
    <Card className="space-y-4">
      <div className="flex items-center justify-between gap-2">
        <p className="text-sm font-semibold text-slate-700">과목별 공부 시간</p>
        <div className="flex items-center gap-1">
          {PERIODS.map((p) => (
            <button
              key={p}
              type="button"
              onClick={() => setDays(p)}
              className={clsx(
                'rounded-full px-2.5 py-0.5 text-xs font-semibold',
                days === p ? 'bg-slate-900 text-white' : 'text-slate-500 hover:bg-slate-100',
              )}
            >
              {p}일
            </button>
          ))}
          {!!subjects.data?.length && (
            <Button variant="ghost" size="sm" onClick={() => setManaging((v) => !v)}>
              {managing ? '완료' : '관리'}
            </Button>
          )}
        </div>
      </div>

      {managing ? (
        <ul className="space-y-1.5">
          {subjects.data?.map((s) => (
            <li key={s.id} className="flex items-center justify-between text-sm">
              <span className="flex items-center gap-2">
                <span className="size-2.5 rounded-full" style={{ backgroundColor: s.color }} />
                {s.name}
              </span>
              <Button variant="ghost" size="sm" onClick={() => onDelete(s.id, s.name)}>
                삭제
              </Button>
            </li>
          ))}
        </ul>
      ) : !data?.subjects.length ? (
        <p className="py-6 text-center text-sm text-slate-400">
          집중 모드에서 과목을 고르고 공부하면
          <br />
          과목별로 얼마나 공부했는지 보여드려요.
        </p>
      ) : (
        <>
          <div className="flex h-3 overflow-hidden rounded-full bg-slate-100" aria-hidden>
            {data.subjects.map((s) => (
              <div key={s.subjectId ?? 'none'} style={{ width: `${s.percent}%`, backgroundColor: s.color }} />
            ))}
          </div>
          <ul className="space-y-2">
            {data.subjects.map((s) => (
              <li key={s.subjectId ?? 'none'} className="flex items-center justify-between text-sm">
                <span className="flex min-w-0 items-center gap-2">
                  <span className="size-2.5 shrink-0 rounded-full" style={{ backgroundColor: s.color }} />
                  <span className="truncate">{s.name}</span>
                  <span className="text-xs text-slate-400">{s.sessions}회</span>
                </span>
                <span className="shrink-0 font-semibold tabular-nums">
                  {formatDuration(s.focusSeconds)} <span className="text-xs font-normal text-slate-400">{s.percent}%</span>
                </span>
              </li>
            ))}
          </ul>
        </>
      )}
    </Card>
  )
}
