import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { type FormEvent, useState } from 'react'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useCreateChallenge, useDeleteChallenge } from '@/api/mutations'
import { challengesQuery } from '@/api/queries'
import type { ChallengeMetric, StudyChallenge, StudyDetail } from '@/api/types'
import { Button, Card, EmptyState, Field, Input, PageLoader, Select } from '@/components/ui'

const METRICS: { value: ChallengeMetric; label: string; unit: string; suggest: number }[] = [
  { value: 'FOCUS_MINUTES', label: '집중 시간(분)', unit: '분', suggest: 300 },
  { value: 'QUIZZES', label: '문제집 풀기(회)', unit: '회', suggest: 5 },
  { value: 'CARDS', label: '복습 카드(장)', unit: '장', suggest: 100 },
  { value: 'XP', label: '경험치(XP)', unit: 'XP', suggest: 500 },
]

/** 스터디 상세의 "챌린지" 탭: 기간 동안 각자 목표 채우기 */
export function ChallengePanel({ study }: { study: StudyDetail }) {
  const { data: challenges = [], isPending } = useQuery(challengesQuery(study.id))
  const [creating, setCreating] = useState(false)
  const active = challenges.filter((c) => c.status !== 'ENDED').length

  if (isPending) return <PageLoader />
  return (
    <div className="space-y-4">
      {creating ? (
        <CreateForm studyId={study.id} onDone={() => setCreating(false)} />
      ) : (
        <div className="flex items-center justify-between gap-3">
          <p className="text-sm text-slate-500">함께 목표를 정하고 각자 채워봐요. 진행 중인 챌린지는 3개까지예요.</p>
          <Button size="sm" className="shrink-0 whitespace-nowrap" onClick={() => setCreating(true)} disabled={active >= 3}>
            🏁 챌린지 열기
          </Button>
        </div>
      )}
      {challenges.length === 0 && !creating ? (
        <EmptyState title="진행 중인 챌린지가 없어요" description="예: '이번 주 각자 5시간 집중', '3일 동안 복습 카드 100장'" />
      ) : (
        challenges.map((c) => <ChallengeCard key={c.id} studyId={study.id} challenge={c} />)
      )}
    </div>
  )
}

function CreateForm({ studyId, onDone }: { studyId: number; onDone: () => void }) {
  const create = useCreateChallenge(studyId)
  const [title, setTitle] = useState('')
  const [metric, setMetric] = useState<ChallengeMetric>('FOCUS_MINUTES')
  const [target, setTarget] = useState(300)
  const [days, setDays] = useState(7)

  const submit = (e: FormEvent) => {
    e.preventDefault()
    create.mutate(
      { title: title.trim(), metric, target, days },
      {
        onSuccess: () => {
          toast.success('챌린지를 열었어요. 스터디원에게 알렸어요!')
          onDone()
        },
        onError: (err) => toast.error(getErrorMessage(err)),
      },
    )
  }

  return (
    <Card>
      <form onSubmit={submit} className="grid gap-3 sm:grid-cols-2">
        <div className="sm:col-span-2">
          <Field label="챌린지 이름">
            <Input value={title} onChange={(e) => setTitle(e.target.value)} maxLength={60} required placeholder="이번 주 각자 5시간 집중" />
          </Field>
        </div>
        <Field label="무엇으로">
          <Select
            value={metric}
            onChange={(e) => {
              const m = e.target.value as ChallengeMetric
              setMetric(m)
              setTarget(METRICS.find((x) => x.value === m)?.suggest ?? 10)
            }}
          >
            {METRICS.map((m) => (
              <option key={m.value} value={m.value}>
                {m.label}
              </option>
            ))}
          </Select>
        </Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label="각자 목표">
            <Input type="number" min={1} max={100000} value={target} onChange={(e) => setTarget(Number(e.target.value))} required />
          </Field>
          <Field label="기간(일)">
            <Input type="number" min={1} max={30} value={days} onChange={(e) => setDays(Number(e.target.value))} required />
          </Field>
        </div>
        <div className="flex justify-end gap-2 sm:col-span-2">
          <Button type="button" variant="ghost" onClick={onDone}>
            취소
          </Button>
          <Button type="submit" disabled={create.isPending || !title.trim()}>
            시작하기
          </Button>
        </div>
      </form>
    </Card>
  )
}

function ChallengeCard({ studyId, challenge: c }: { studyId: number; challenge: StudyChallenge }) {
  const remove = useDeleteChallenge(studyId)
  const ended = c.status === 'ENDED'
  return (
    <Card className={clsx(ended && 'opacity-75')}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="font-bold">
            {ended ? '🏁' : '🔥'} {c.title}
          </p>
          <p className="mt-0.5 text-xs text-slate-400">
            {c.metricLabel} {c.target.toLocaleString()}
            {c.unit} · {c.startDate} ~ {c.endDate} ·{' '}
            {ended ? '끝났어요' : c.daysLeft === 1 ? '오늘 마감' : `${c.daysLeft}일 남음`} · 달성 {c.completed}/{c.participants}명
          </p>
        </div>
        <div className="flex items-center gap-2">
          {c.mine && (
            <span className={clsx('text-sm font-bold', c.mine.done ? 'text-emerald-600' : 'text-slate-600')}>
              {c.mine.done ? '✅ 달성!' : `내 진행 ${c.mine.percent}%`}
            </span>
          )}
          {c.canDelete && (
            <Button
              size="sm"
              variant="ghost"
              onClick={() => {
                if (!window.confirm('챌린지를 지울까요?')) return
                remove.mutate(c.id, { onError: (e) => toast.error(getErrorMessage(e)) })
              }}
            >
              삭제
            </Button>
          )}
        </div>
      </div>
      <ul className="mt-3 space-y-2">
        {c.members.map((m) => (
          <li key={m.memberId} className="flex items-center gap-3 text-sm">
            <span className={clsx('w-24 shrink-0 truncate', m.me ? 'font-bold text-brand-700' : 'text-slate-600')}>
              {m.done && '✅ '}
              {m.nickname}
            </span>
            <span className="h-2 flex-1 overflow-hidden rounded-full bg-slate-100">
              <span
                className={clsx('block h-full rounded-full', m.done ? 'bg-emerald-500' : 'bg-brand-500')}
                style={{ width: `${m.percent}%` }}
              />
            </span>
            <span className="w-24 shrink-0 text-right text-xs tabular-nums text-slate-500">
              {m.value.toLocaleString()} / {c.target.toLocaleString()}
              {c.unit}
            </span>
          </li>
        ))}
      </ul>
    </Card>
  )
}
