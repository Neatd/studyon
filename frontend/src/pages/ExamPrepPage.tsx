import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useGenerateQuiz, useLinkExamNotebook, useStartMock } from '@/api/mutations'
import { examPrepQuery, notebooksQuery } from '@/api/queries'
import type { ExamPrep, PrepDay, PrepTask } from '@/api/types'
import { Badge, Button, Card, EmptyState, LinkButton, PageLoader, Select } from '@/components/ui'
import { dDayLabel } from '@/features/subject/subjectColors'

/**
 * 시험 대비 모드: 시험 범위(AI 노트북)의 개념 숙련도로
 * 준비도 · 오늘 할 일 · 시험 날까지 일정 · 모의고사 점수 추이를 보여 준다.
 * 계획은 서버가 열 때마다 다시 짜므로, 문제를 풀고 돌아오면 바로 바뀐다.
 */
export default function ExamPrepPage() {
  const examId = Number(useParams().examId)
  const { data: prep, isPending, error } = useQuery(examPrepQuery(examId))

  if (isPending) return <PageLoader />
  if (!prep) {
    return (
      <EmptyState
        title={getErrorMessage(error, '시험 일정을 찾을 수 없어요')}
        action={<LinkButton to="/">홈으로</LinkButton>}
      />
    )
  }
  const { exam } = prep

  return (
    <div className="space-y-6">
      <div>
        <Link to="/" className="text-sm font-medium text-brand-600 hover:underline">
          ← 홈
        </Link>
        <div className="mt-1 flex flex-wrap items-center gap-3">
          <h1 className="text-xl font-bold text-slate-900">📝 {exam.title} 대비</h1>
          <span
            className={clsx(
              'rounded-lg px-2 py-0.5 text-sm font-bold tabular-nums',
              exam.dDay <= 7 ? 'bg-rose-50 text-rose-600' : 'bg-brand-50 text-brand-700',
            )}
          >
            {dDayLabel(exam.dDay)}
          </span>
          <span className="text-sm text-slate-400">{exam.examDate}</span>
        </div>
      </div>

      {exam.notebookId === null || !prep.plan ? (
        <NotebookPicker examId={examId} current={null} />
      ) : (
        <Prepared prep={prep} notebookId={exam.notebookId} />
      )}
    </div>
  )
}

function NotebookPicker({ examId, current, onDone }: { examId: number; current: number | null; onDone?: () => void }) {
  const { data: notebooks = [], isPending } = useQuery(notebooksQuery)
  const link = useLinkExamNotebook(examId)
  const [selected, setSelected] = useState<number | null>(current)

  if (isPending) return <PageLoader />
  return (
    <Card className="space-y-3">
      <p className="font-semibold">시험 범위가 되는 AI 노트북을 골라 주세요</p>
      <p className="text-sm text-slate-500">
        노트북의 자료와 문제 풀이 결과로 개념별 숙련도를 계산해서, 시험 날까지 무엇을 언제 공부할지 짜 드려요.
      </p>
      {notebooks.length === 0 ? (
        <LinkButton to="/notebooks">AI 노트북 만들러 가기</LinkButton>
      ) : (
        <div className="flex flex-wrap gap-2">
          <Select
            aria-label="시험 범위 노트북"
            className="max-w-xs"
            value={selected ?? ''}
            onChange={(e) => setSelected(e.target.value ? Number(e.target.value) : null)}
          >
            <option value="">노트북 선택</option>
            {notebooks.map((n) => (
              <option key={n.id} value={n.id}>
                {n.emoji} {n.title}
              </option>
            ))}
          </Select>
          <Button
            disabled={selected === null}
            loading={link.isPending}
            onClick={() =>
              selected !== null &&
              link.mutate(selected, { onSuccess: () => onDone?.(), onError: (e) => toast.error(getErrorMessage(e)) })
            }
          >
            이 노트북으로 대비하기
          </Button>
        </div>
      )}
    </Card>
  )
}

function Prepared({ prep, notebookId }: { prep: ExamPrep; notebookId: number }) {
  const [changing, setChanging] = useState(false)
  const plan = prep.plan!
  const [today, ...rest] = plan.days

  return (
    <>
      <div className="grid gap-6 lg:grid-cols-[1fr_1fr]">
        <ReadinessCard prep={prep} onChange={() => setChanging(true)} />
        <TodayCard examId={prep.exam.id} notebookId={notebookId} day={today} prep={prep} />
      </div>
      {changing && <NotebookPicker examId={prep.exam.id} current={notebookId} onDone={() => setChanging(false)} />}
      <div className="grid gap-6 lg:grid-cols-[1fr_340px]">
        <ScheduleCard days={rest} examDate={prep.exam.examDate} />
        <div className="space-y-6">
          <MocksCard mocks={prep.mocks} />
          <ConceptsCard prep={prep} />
        </div>
      </div>
    </>
  )
}

function ReadinessCard({ prep, onChange }: { prep: ExamPrep; onChange: () => void }) {
  const r = prep.readiness
  const tone = r === null ? 'text-slate-400' : r >= 80 ? 'text-emerald-600' : r >= 60 ? 'text-amber-600' : 'text-rose-600'
  const bar = r === null ? 'bg-slate-300' : r >= 80 ? 'bg-emerald-500' : r >= 60 ? 'bg-amber-500' : 'bg-rose-500'
  const { counts } = prep
  return (
    <Card>
      <div className="flex items-start justify-between gap-2">
        <p className="text-sm font-semibold text-slate-700">준비도</p>
        <button type="button" onClick={onChange} className="text-xs text-slate-400 hover:text-brand-600">
          📒 {prep.exam.notebookTitle} · 바꾸기
        </button>
      </div>
      <p className={clsx('mt-2 text-5xl font-bold tabular-nums', tone)} aria-label="준비도">
        {r === null ? '?' : `${r}%`}
      </p>
      <div className="mt-3 h-2 overflow-hidden rounded-full bg-slate-100">
        <div className={clsx('h-full rounded-full', bar)} style={{ width: `${r ?? 0}%` }} />
      </div>
      <p className="mt-3 text-sm font-medium text-slate-700">{prep.plan?.headline}</p>
      <div className="mt-3 flex flex-wrap gap-1.5 text-xs">
        <Badge tone="green">숙련 {counts.mastered}</Badge>
        <Badge tone="amber">익히는 중 {counts.learning}</Badge>
        <Badge tone="slate">약점 {counts.weak}</Badge>
        {counts.untested > 0 && <Badge tone="brand">아직 확인 안 함 {counts.untested}</Badge>}
      </div>
      <p className="mt-3 text-xs text-slate-400">
        개념별 숙련도 평균이에요. 최근 결과일수록 크게 반영하고, 아직 문제로 확인하지 않은 개념은 40%로 계산해요.
      </p>
    </Card>
  )
}

const KIND_ICON: Record<PrepTask['kind'], string> = {
  MOCK_EXAM: '📝',
  NEW_CONCEPTS: '🆕',
  WEAK_DRILL: '🎯',
  CARD_REVIEW: '🃏',
  FINAL_REVIEW: '📚',
  EXAM_DAY: '🍀',
}

function TodayCard({ examId, notebookId, day, prep }: { examId: number; notebookId: number; day: PrepDay; prep: ExamPrep }) {
  const navigate = useNavigate()
  const startMock = useStartMock(examId)
  const generate = useGenerateQuiz(notebookId)
  const [busy, setBusy] = useState<string | null>(null)

  const drill = (task: PrepTask) => {
    setBusy(task.kind)
    generate.mutate(
      {
        count: 5,
        difficulty: 'NORMAL',
        types: ['MULTIPLE_CHOICE', 'TRUE_FALSE', 'SHORT_ANSWER'],
        focus: task.concepts.join(', ').slice(0, 100),
      },
      {
        onSuccess: (quiz) => navigate(`/quizzes/${quiz.id}`),
        onError: (e) => toast.error(getErrorMessage(e)),
        onSettled: () => setBusy(null),
      },
    )
  }
  const mock = () => {
    setBusy('MOCK_EXAM')
    startMock.mutate(undefined, {
      onSuccess: ({ quizId }) => navigate(`/quizzes/${quizId}`),
      onError: (e) => toast.error(getErrorMessage(e)),
      onSettled: () => setBusy(null),
    })
  }

  const action = (task: PrepTask) => {
    if (task.kind === 'MOCK_EXAM') {
      const taken = prep.mocks.find((m) => m.round === task.round)
      if (task.done && taken) return <LinkButton size="sm" variant="ghost" to={`/quizzes/${taken.quizId}`}>결과 보기</LinkButton>
      return (
        <Button size="sm" onClick={mock} loading={busy === 'MOCK_EXAM'} disabled={busy !== null}>
          {taken ? '이어서 풀기' : '모의고사 보기'}
        </Button>
      )
    }
    if (task.kind === 'WEAK_DRILL' || task.kind === 'NEW_CONCEPTS') {
      return (
        <Button size="sm" variant={task.done ? 'ghost' : 'primary'} onClick={() => drill(task)} loading={busy === task.kind} disabled={busy !== null}>
          {task.done ? '더 풀기' : '문제 풀기'}
        </Button>
      )
    }
    if (task.kind === 'CARD_REVIEW' || task.kind === 'FINAL_REVIEW') {
      return task.done ? null : (
        <LinkButton size="sm" to={`/review?notebook=${notebookId}`}>
          복습하기
        </LinkButton>
      )
    }
    return null
  }

  return (
    <Card>
      <p className="text-sm font-semibold text-slate-700">
        오늘 할 일 <span className="font-normal text-slate-400">· 약 {day.tasks.reduce((s, t) => s + t.minutes, 0)}분</span>
      </p>
      {day.tasks.length === 0 ? (
        <p className="py-6 text-center text-sm text-slate-400">오늘은 정해진 할 일이 없어요. 복습 카드로 가볍게 감을 유지해요.</p>
      ) : (
        <ul className="mt-3 space-y-3" aria-label="오늘 할 일">
          {day.tasks.map((t) => (
            <li key={`${t.kind}-${t.round}`} className={clsx('flex items-start gap-3 rounded-xl border p-3', t.done ? 'border-emerald-100 bg-emerald-50/50' : 'border-slate-100')}>
              <span className="text-xl" aria-hidden>
                {t.done ? '✅' : KIND_ICON[t.kind]}
              </span>
              <div className="min-w-0 flex-1">
                <p className={clsx('text-sm font-medium', t.done && 'text-slate-500')}>{t.title}</p>
                {t.concepts.length > 0 && <p className="mt-0.5 truncate text-xs text-slate-500">{t.concepts.join(' · ')}</p>}
                <p className="mt-0.5 text-xs text-slate-400">약 {t.minutes}분</p>
              </div>
              {action(t)}
            </li>
          ))}
        </ul>
      )}
      {busy && <p className="mt-3 text-xs text-slate-400">문제를 만드는 중이에요… AI 로 만들면 최대 1분 정도 걸려요.</p>}
    </Card>
  )
}

const WEEKDAY = ['일', '월', '화', '수', '목', '금', '토']

function ScheduleCard({ days, examDate }: { days: PrepDay[]; examDate: string }) {
  const lastShown = days.at(-1)?.date
  return (
    <Card className="p-0">
      <p className="border-b border-slate-100 px-5 py-3 text-sm font-semibold text-slate-700">시험까지 일정</p>
      <ol className="divide-y divide-slate-50" aria-label="시험까지 일정">
        {days.map((d) => {
          const date = new Date(`${d.date}T00:00:00`)
          const mock = d.tasks.some((t) => t.kind === 'MOCK_EXAM')
          return (
            <li key={d.date} className={clsx('flex gap-4 px-5 py-2.5', mock && 'bg-brand-50/40', d.dDay === 0 && 'bg-rose-50/50')}>
              <div className="w-20 shrink-0">
                <p className="text-sm font-medium tabular-nums">
                  {date.getMonth() + 1}/{date.getDate()} ({WEEKDAY[date.getDay()]})
                </p>
                <p className="text-xs text-slate-400">{dDayLabel(d.dDay)}</p>
              </div>
              <div className="min-w-0 flex-1 space-y-0.5 text-sm">
                {d.tasks.length === 0 ? (
                  <p className="text-slate-400">복습 카드로 가볍게</p>
                ) : (
                  d.tasks.map((t) => (
                    <p key={`${t.kind}-${t.round}`} className={clsx('truncate', t.kind === 'MOCK_EXAM' && 'font-semibold text-brand-700')}>
                      {KIND_ICON[t.kind]} {t.title}
                      {t.concepts.length > 0 && <span className="text-slate-400"> · {t.concepts.join(', ')}</span>}
                    </p>
                  ))
                )}
              </div>
            </li>
          )
        })}
      </ol>
      {lastShown && lastShown < examDate && (
        <p className="px-5 py-3 text-xs text-slate-400">30일 뒤까지 보여 줘요. 날이 지날수록 이어서 채워져요.</p>
      )}
    </Card>
  )
}

function MocksCard({ mocks }: { mocks: ExamPrep['mocks'] }) {
  return (
    <Card>
      <p className="text-sm font-semibold text-slate-700">모의고사 점수</p>
      {mocks.length === 0 ? (
        <p className="py-3 text-sm text-slate-400">아직 본 모의고사가 없어요.</p>
      ) : (
        <ul className="mt-3 space-y-2" aria-label="모의고사 점수">
          {mocks.map((m) => (
            <li key={m.round} className="flex items-center gap-3 text-sm">
              <Link to={`/quizzes/${m.quizId}`} className="w-12 shrink-0 font-medium text-brand-700 hover:underline">
                {m.round}회
              </Link>
              <div className="h-2 flex-1 overflow-hidden rounded-full bg-slate-100">
                <div className="h-full rounded-full bg-brand-500" style={{ width: `${m.percent ?? 0}%` }} />
              </div>
              <span className="w-16 text-right tabular-nums text-slate-600">{m.percent === null ? '안 풂' : `${m.percent}점`}</span>
            </li>
          ))}
        </ul>
      )}
      <p className="mt-3 text-xs text-slate-400">첫 풀이 점수예요. 약한 개념 위주로 15문제가 나와요.</p>
    </Card>
  )
}

function ConceptsCard({ prep }: { prep: ExamPrep }) {
  const shaky = prep.concepts.filter((c) => c.level !== 'MASTERED')
  return (
    <Card>
      <p className="text-sm font-semibold text-slate-700">다시 볼 개념</p>
      {shaky.length === 0 && prep.untested.length === 0 ? (
        <p className="py-3 text-sm text-slate-400">
          {prep.concepts.length === 0 ? '문제를 풀면 개념별 숙련도가 쌓여요.' : '모든 개념이 숙련이에요! 🎉'}
        </p>
      ) : (
        <ul className="mt-3 space-y-2">
          {shaky.slice(0, 8).map((c) => (
            <li key={c.concept} className="flex items-center gap-2 text-sm">
              <span className="min-w-0 flex-1 truncate">{c.concept}</span>
              <span className={clsx('tabular-nums', c.level === 'WEAK' ? 'text-rose-600' : 'text-amber-600')}>{c.percent}%</span>
            </li>
          ))}
        </ul>
      )}
      {prep.untested.length > 0 && (
        <p className="mt-3 text-xs text-slate-500">아직 확인 안 함: {prep.untested.join(', ')}</p>
      )}
    </Card>
  )
}
