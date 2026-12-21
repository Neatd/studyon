import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { Link } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useCreateExam, useDeleteExam } from '@/api/mutations'
import { examsQuery } from '@/api/queries'
import { Button, Card, Input } from '@/components/ui'
import { dDayLabel } from './subjectColors'

function todayIso() {
  const now = new Date()
  return new Date(now.getTime() - now.getTimezoneOffset() * 60_000).toISOString().slice(0, 10)
}

/** 다가오는 시험 D-day */
export function ExamCard() {
  const { data: exams = [] } = useQuery(examsQuery)
  const create = useCreateExam()
  const remove = useDeleteExam()
  const [adding, setAdding] = useState(false)
  const [title, setTitle] = useState('')
  const [examDate, setExamDate] = useState('')

  const onAdd = () => {
    if (!title.trim() || !examDate) return
    create.mutate(
      { title: title.trim(), examDate },
      {
        onSuccess: () => {
          setAdding(false)
          setTitle('')
          setExamDate('')
        },
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    )
  }

  return (
    <Card className="space-y-3">
      <div className="flex items-center justify-between">
        <p className="text-sm font-semibold text-slate-700">시험 D-day</p>
        {!adding && (
          <Button variant="ghost" size="sm" onClick={() => setAdding(true)}>
            + 추가
          </Button>
        )}
      </div>

      {adding && (
        <div className="space-y-2 rounded-xl bg-slate-50 p-3">
          <Input
            placeholder="시험 이름 (예: 정보처리기사 필기)"
            maxLength={50}
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            aria-label="시험 이름"
          />
          <Input type="date" min={todayIso()} value={examDate} onChange={(e) => setExamDate(e.target.value)} aria-label="시험 날짜" />
          <div className="flex justify-end gap-2">
            <Button size="sm" variant="ghost" onClick={() => setAdding(false)}>
              취소
            </Button>
            <Button size="sm" onClick={onAdd} loading={create.isPending} disabled={!title.trim() || !examDate}>
              저장
            </Button>
          </div>
        </div>
      )}

      {exams.length === 0 && !adding ? (
        <p className="py-4 text-center text-sm text-slate-400">준비 중인 시험을 등록하면 남은 날을 세어드려요.</p>
      ) : (
        <ul className="space-y-2">
          {exams.map((exam) => (
            <li key={exam.id} className="group flex items-center gap-3">
              <span
                className={clsx(
                  'w-16 shrink-0 rounded-lg py-1 text-center text-sm font-bold tabular-nums',
                  exam.dDay <= 7 ? 'bg-rose-50 text-rose-600' : 'bg-brand-50 text-brand-700',
                )}
              >
                {dDayLabel(exam.dDay)}
              </span>
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-medium">{exam.title}</p>
                <p className="text-xs text-slate-400">{exam.examDate}</p>
              </div>
              <Link
                to={`/exams/${exam.id}`}
                className="shrink-0 rounded-lg px-2 py-1 text-xs font-semibold text-brand-600 hover:bg-brand-50"
                aria-label={`${exam.title} 시험 대비`}
              >
                대비하기 →
              </Link>
              <button
                type="button"
                className="text-xs text-slate-400 opacity-0 group-hover:opacity-100 hover:text-rose-600 focus:opacity-100"
                onClick={() => remove.mutate(exam.id)}
                aria-label={`${exam.title} 삭제`}
              >
                삭제
              </button>
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}
