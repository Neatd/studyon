import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useStartTogether, useStopTogether, useTogetherAway } from '@/api/mutations'
import { studyQuery } from '@/api/queries'
import type { TogetherParticipant, TogetherSession, TogetherState } from '@/api/types'
import { Badge, Button, Card, EmptyState, Field, LinkButton, PageLoader, Select } from '@/components/ui'
import { usePresenceHeartbeat } from '@/features/presence/usePresenceHeartbeat'
import { formatClock, formatSpan, phaseAt, type TogetherPhase, totalMs } from '@/features/together/togetherTimer'
import { useTogetherRecorder } from '@/features/together/useTogetherRecorder'
import { type RoomStatus, useTogetherRoom } from '@/features/together/useTogetherRoom'
import { useAuthStore } from '@/stores/auth'

/**
 * 함께 집중: 스터디원끼리 같은 뽀모도로를 돌린다. 카메라 없이 이 페이지를 열어 두기만 하면 된다.
 * - 타이머는 서버가 정한 시작 시각으로 각자 계산 → 모두의 화면이 같은 순간에 집중/휴식으로 바뀐다
 * - 방에 누가 있는지, 누가 자리를 비웠는지는 SSE 로 바로 보인다
 * - 집중 라운드가 끝날 때마다 자리에 있던 시간만큼 내 학습 기록에 남는다
 */
export default function TogetherPage() {
  const studyId = Number(useParams().studyId)
  const { data: study } = useQuery(studyQuery(studyId))
  const me = useAuthStore((s) => s.member)
  const room = useTogetherRoom(studyId)
  const now = useTicker(room.serverNow)

  const session = room.state?.session ?? null
  const phase = session ? phaseAt(session, now) : null
  const myself = room.state?.participants.find((p) => p.memberId === me?.id)
  const away = myself?.away ?? false
  const focusing = phase?.kind === 'FOCUS'
  const live = room.status === 'live'

  const segmentEndsAt = focusing ? room.toLocal(phase.endsAt) : null
  useTogetherRecorder(studyId, session && focusing ? `${session.id}-${phase.round}` : null, focusing && !away && live, segmentEndsAt)
  usePresenceHeartbeat(focusing && !away && live)
  usePhaseCues(!!room.state, session, phase, now, me?.id)

  if (room.status === 'denied') {
    return (
      <EmptyState
        title={room.error ?? '들어갈 수 없어요'}
        action={<LinkButton to={`/studies/${studyId}`}>스터디로 돌아가기</LinkButton>}
      />
    )
  }
  if (!room.state) return <PageLoader />

  const canStop = !!session && (session.hostId === me?.id || study?.myRole === 'LEADER')

  return (
    <div>
      <div className="mb-4 flex flex-wrap items-end justify-between gap-2">
        <div>
          <Link to={`/studies/${studyId}`} className="text-sm font-medium text-brand-600 hover:underline">
            ← 스터디로
          </Link>
          <h1 className="mt-1 text-xl font-bold text-slate-900">⏱ 함께 집중 · {study?.name ?? '스터디'}</h1>
        </div>
        <ConnectionBadge status={room.status} />
      </div>

      <div className="grid gap-6 lg:grid-cols-[1fr_320px]">
        <Card className="p-6 sm:p-8">
          {session && phase && phase.kind !== 'DONE' ? (
            <RunningTimer
              studyId={studyId}
              session={session}
              phase={phase}
              now={now}
              away={away}
              canStop={canStop}
              live={live}
            />
          ) : (
            <StartForm studyId={studyId} onStarted={room.apply} />
          )}
        </Card>
        <Participants participants={room.state.participants} myId={me?.id} phase={phase} />
      </div>
    </div>
  )
}

/** 0.5초마다 다시 그려서 남은 시간을 갱신 (서버 시계 기준 지금을 돌려준다) */
function useTicker(serverNow: () => number) {
  const [now, setNow] = useState(serverNow)
  useEffect(() => {
    const id = window.setInterval(() => setNow(serverNow()), 500)
    return () => window.clearInterval(id)
  }, [serverNow])
  return now
}

/** 시작·집중 ↔ 휴식이 바뀌는 순간 짧은 소리와 안내, 탭 제목에 남은 시간 (들어오자마자는 조용히) */
function usePhaseCues(ready: boolean, session: TogetherSession | null, phase: TogetherPhase | null, now: number, myId?: number) {
  const key = session && phase ? `${session.id}-${phase.kind}-${phase.round}` : null
  const previous = useRef<string | null | undefined>(undefined)
  useEffect(() => {
    if (!ready) return
    const before = previous.current
    previous.current = key
    if (before === undefined || before === key || !key || !session || !phase) return
    if (before === null || !before.startsWith(`${session.id}-`)) {
      chime(880)
      toast(session.hostId === myId ? '🔥 함께 집중을 시작했어요. 모두에게 같은 타이머가 보여요' : `🔥 ${session.hostNickname}님이 함께 집중을 시작했어요`)
    } else if (phase.kind === 'BREAK') {
      chime(660)
      toast(`☕ 쉬는 시간이에요 (${session.breakMinutes}분)`)
    } else if (phase.kind === 'FOCUS') {
      chime(880)
      toast(`🔥 ${phase.round}라운드 집중 시작!`)
    } else {
      chime(660)
      toast.success('🎉 함께 집중을 모두 마쳤어요. 수고했어요!')
    }
  }, [ready, key, session, phase, myId])

  // 1초마다 제목이 바뀌지 않게 분 단위로
  const title =
    phase && phase.kind !== 'DONE'
      ? `${Math.max(1, Math.ceil((phase.endsAt - now) / 60_000))}분 ${phase.kind === 'FOCUS' ? '집중' : '휴식'}`
      : null
  useEffect(() => {
    if (!title) return
    const original = document.title
    document.title = `${title} · StudyOn`
    return () => {
      document.title = original
    }
  }, [title])
}

function chime(frequency: number) {
  try {
    const AudioCtx = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext
    if (!AudioCtx) return
    const ctx = new AudioCtx()
    const osc = ctx.createOscillator()
    const gain = ctx.createGain()
    osc.frequency.value = frequency
    gain.gain.setValueAtTime(0.15, ctx.currentTime)
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.6)
    osc.connect(gain).connect(ctx.destination)
    osc.start()
    osc.stop(ctx.currentTime + 0.6)
    osc.onended = () => void ctx.close()
  } catch {
    // 소리는 덤
  }
}

function ConnectionBadge({ status }: { status: RoomStatus }) {
  if (status === 'live') return <Badge tone="green">● 실시간 연결됨</Badge>
  return <Badge tone="amber">{status === 'connecting' ? '연결하는 중…' : '다시 연결하는 중…'}</Badge>
}

function RunningTimer({
  studyId,
  session,
  phase,
  now,
  away,
  canStop,
  live,
}: {
  studyId: number
  session: TogetherSession
  phase: TogetherPhase
  now: number
  away: boolean
  canStop: boolean
  live: boolean
}) {
  const stop = useStopTogether(studyId)
  const setAway = useTogetherAway(studyId)
  const focusing = phase.kind === 'FOCUS'
  const length = phase.endsAt - phase.startedAt
  const progress = length > 0 ? Math.min(1, (now - phase.startedAt) / length) : 1
  const endsAt = new Date(session.endsAt).toLocaleTimeString('ko-KR', { hour: 'numeric', minute: '2-digit' })

  return (
    <div className="text-center">
      <p className={clsx('text-sm font-semibold', focusing ? 'text-brand-700' : 'text-emerald-700')}>
        {focusing ? `집중 ${phase.round} / ${session.rounds} 라운드` : `쉬는 시간 · 다음은 ${phase.round + 1}라운드`}
      </p>
      <p
        className={clsx('mt-2 font-bold tabular-nums tracking-tight', focusing ? 'text-slate-900' : 'text-emerald-700', 'text-6xl sm:text-7xl')}
        role="timer"
        aria-label="남은 시간"
      >
        {formatClock(phase.endsAt - now)}
      </p>
      <div className="mx-auto mt-5 h-2 max-w-md overflow-hidden rounded-full bg-slate-100">
        <div
          key={`${phase.kind}-${phase.round}`} // 단계가 바뀔 때 막대가 거꾸로 줄어드는 애니메이션 없이 새로 시작
          className={clsx('h-full rounded-full transition-[width] duration-500', focusing ? 'bg-brand-600' : 'bg-emerald-500')}
          style={{ width: `${progress * 100}%` }}
        />
      </div>
      <p className="mt-4 text-sm text-slate-500">
        {session.hostNickname}님이 시작 · {session.focusMinutes}분 집중 · {session.breakMinutes}분 휴식 · {endsAt}에 끝나요
      </p>

      <div className="mt-6 flex flex-wrap justify-center gap-2">
        <Button
          variant={away ? 'primary' : 'secondary'}
          aria-pressed={away}
          disabled={!live}
          loading={setAway.isPending}
          onClick={() => setAway.mutate(!away, { onError: (e) => toast.error(getErrorMessage(e)) })}
        >
          {away ? '🙋 돌아왔어요' : '🚶 잠깐 자리 비움'}
        </Button>
        {canStop && (
          <Button
            variant="ghost"
            loading={stop.isPending}
            onClick={() => {
              if (!window.confirm('모두의 함께 집중을 멈출까요?')) return
              stop.mutate(undefined, { onError: (e) => toast.error(getErrorMessage(e)) })
            }}
          >
            멈추기
          </Button>
        )}
      </div>
      <p className="mt-4 text-xs text-slate-400">
        {away
          ? '자리 비운 동안은 집중 시간에 들어가지 않아요.'
          : '집중 라운드가 끝날 때마다 자리에 있던 시간만큼 내 학습 기록(이 스터디)에 저장돼요.'}
      </p>
    </div>
  )
}

const PRESETS = [
  { label: '25분 집중 · 5분 휴식', focus: 25, rest: 5 },
  { label: '50분 집중 · 10분 휴식', focus: 50, rest: 10 },
  { label: '15분 집중 · 3분 휴식', focus: 15, rest: 3 },
] as const

function StartForm({ studyId, onStarted }: { studyId: number; onStarted: (s: TogetherState) => void }) {
  const start = useStartTogether(studyId)
  const [preset, setPreset] = useState(0)
  const [rounds, setRounds] = useState(4)
  const { focus, rest } = PRESETS[preset]
  const total = totalMs({ focusMinutes: focus, breakMinutes: rest, rounds })

  return (
    <div>
      <p className="text-lg font-bold text-slate-900">같이 시작해요</p>
      <p className="mt-1 text-sm text-slate-500">
        시작하면 이 스터디원 모두의 화면에서 같은 타이머가 돌아가요. 방에 없는 스터디원에게는 알림이 가요.
      </p>
      <div className="mt-5 grid gap-2 sm:grid-cols-3" role="radiogroup" aria-label="집중·휴식 시간">
        {PRESETS.map((p, i) => (
          <button
            key={p.label}
            type="button"
            role="radio"
            aria-checked={preset === i}
            onClick={() => setPreset(i)}
            className={clsx(
              'rounded-xl border px-3 py-3 text-sm font-semibold transition-colors',
              preset === i ? 'border-brand-600 bg-brand-50 text-brand-700' : 'border-slate-200 text-slate-600 hover:border-slate-300',
            )}
          >
            {p.label}
          </button>
        ))}
      </div>
      <div className="mt-4 max-w-xs">
        <Field label="라운드" hint={`모두 ${formatSpan(total)} (마지막 라운드 뒤에는 휴식 없음)`}>
          <Select value={rounds} onChange={(e) => setRounds(Number(e.target.value))}>
            {[1, 2, 3, 4, 5, 6, 7, 8].map((n) => (
              <option key={n} value={n}>
                {n}라운드
              </option>
            ))}
          </Select>
        </Field>
      </div>
      <Button
        className="mt-6"
        size="lg"
        loading={start.isPending}
        onClick={() =>
          start.mutate(
            { focusMinutes: focus, breakMinutes: rest, rounds },
            { onSuccess: onStarted, onError: (e) => toast.error(getErrorMessage(e)) },
          )
        }
      >
        ⏱ 함께 시작하기
      </Button>
    </div>
  )
}

function Participants({
  participants,
  myId,
  phase,
}: {
  participants: TogetherParticipant[]
  myId?: number
  phase: TogetherPhase | null
}) {
  const running = phase && phase.kind !== 'DONE'
  const label = (p: TogetherParticipant) =>
    p.away ? '자리 비움' : !running ? '대기 중' : phase.kind === 'FOCUS' ? '집중 중' : '쉬는 중'
  const tone = (p: TogetherParticipant) =>
    p.away ? 'slate' : !running ? 'slate' : phase.kind === 'FOCUS' ? 'brand' : 'green'

  return (
    <Card className="p-0">
      <p className="border-b border-slate-100 px-4 py-3 text-sm font-semibold">
        방에 있는 사람 <span className="text-brand-600">{participants.length}</span>
      </p>
      <ul className="divide-y divide-slate-100" aria-label="방에 있는 사람">
        {participants.map((p) => (
          <li key={p.memberId} className="flex items-center gap-3 px-4 py-3">
            <div
              className={clsx(
                'flex size-9 items-center justify-center rounded-full text-sm font-bold',
                p.away ? 'bg-slate-100 text-slate-400' : 'bg-brand-100 text-brand-700',
              )}
            >
              {p.nickname.slice(0, 1)}
            </div>
            <p className="min-w-0 flex-1 truncate text-sm font-medium">
              {p.nickname}
              {p.memberId === myId && <span className="ml-1 text-xs text-brand-600">(나)</span>}
            </p>
            <Badge tone={tone(p)}>{label(p)}</Badge>
          </li>
        ))}
      </ul>
      <p className="px-4 py-3 text-xs text-slate-400">이 페이지를 열어 두면 방에 있는 것으로 보여요. 카메라는 쓰지 않아요.</p>
    </Card>
  )
}
