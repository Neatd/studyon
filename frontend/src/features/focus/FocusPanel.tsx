import { clsx } from 'clsx'
import { useCallback, useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useRecordStudyLog } from '@/api/mutations'
import { usePresenceHeartbeat } from '@/features/presence/usePresenceHeartbeat'
import { SubjectPicker } from '@/features/subject/SubjectPicker'
import { Button, Card, Select } from '@/components/ui'
import { formatClock, formatDuration } from '@/lib/format'
import { PoseOverlay } from '../posture/PoseOverlay'
import { ISSUE_MESSAGES, type PostureIssue, type PostureStatus } from '../posture/postureRules'
import { useCamera } from '../posture/useCamera'
import { ISSUE_GUIDES } from '../posture/postureGuides'
import { usePostureDetector, type PoseModelChoice } from '../posture/usePostureDetector'
import { useFocusTimer } from './useFocusTimer'

const MIN_RECORD_SECONDS = 30
/** 연속으로 이만큼 집중하면 스트레칭 알림 */
const BREAK_EVERY_SECONDS = 50 * 60
const MODEL_STORAGE_KEY = 'studyon.posture.model'

function beep() {
  try {
    const ctx = new AudioContext()
    const osc = ctx.createOscillator()
    const gain = ctx.createGain()
    osc.frequency.value = 880
    gain.gain.value = 0.08
    osc.connect(gain).connect(ctx.destination)
    osc.start()
    osc.stop(ctx.currentTime + 0.25)
    osc.onended = () => void ctx.close()
  } catch {
    // 오디오를 지원하지 않는 환경은 무시
  }
}

function loadModelChoice(): PoseModelChoice {
  try {
    const saved = localStorage.getItem(MODEL_STORAGE_KEY)
    return saved === 'full' || saved === 'lite' ? saved : 'auto'
  } catch {
    return 'auto'
  }
}

/** 같은 자세 문제로 이만큼 경고를 받으면 맞춤 스트레칭을 권한다 */
const STRETCH_AFTER_WARNINGS = 3

/** 분 단위 자세 품질 미니 그래프 */
function QualitySparkline({ values }: { values: number[] }) {
  if (values.length < 2) return null
  const w = 120
  const h = 28
  const points = values.map((v, i) => `${(i / (values.length - 1)) * w},${h - (v / 100) * h}`).join(' ')
  return (
    <svg width={w} height={h} className="overflow-visible" aria-label={`분 단위 자세 품질 ${values.join(', ')}`}>
      <polyline points={points} fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" />
    </svg>
  )
}

/** 화상방에서 다른 스터디원에게 보여줄 내 상태 */
export interface FocusState {
  timer: 'idle' | 'running' | 'paused'
  posture: PostureStatus
  elapsed: number
}

/**
 * 집중 타이머 + 실시간 자세 감지 + 학습 기록 저장
 * 개인 집중 모드와 스터디 화상방에서 함께 사용한다.
 */
export function FocusPanel({
  studyId,
  showPreview = true,
  onStateChange,
}: {
  studyId?: number
  showPreview?: boolean
  onStateChange?: (state: FocusState) => void
}) {
  const timer = useFocusTimer()
  const active = timer.state !== 'idle'
  const camera = useCamera(active)
  const [sound, setSound] = useState(true)
  const [model, setModel] = useState<PoseModelChoice>(loadModelChoice)
  const warningCountsRef = useRef<Partial<Record<PostureIssue, number>>>({})
  const lastBreakRef = useRef(0)

  const onWarning = useCallback(
    (issues: PostureIssue[]) => {
      if (sound) beep()
      toast.warning(issues[0] ? ISSUE_MESSAGES[issues[0]] : '자세를 바르게 해주세요!', { id: 'posture-warning' })
      // 같은 문제가 반복되면 그 문제에 맞는 스트레칭을 한 번 권한다
      for (const issue of issues) {
        const count = (warningCountsRef.current[issue] ?? 0) + 1
        warningCountsRef.current[issue] = count
        if (count === STRETCH_AFTER_WARNINGS) {
          const guide = ISSUE_GUIDES[issue]
          toast.info(`🙆 ${guide.stretch.name}: ${guide.stretch.how}`, { duration: 15_000, description: guide.tip })
          break
        }
      }
    },
    [sound],
  )

  const posture = usePostureDetector(camera.videoRef, {
    enabled: active && camera.ready && timer.state === 'running',
    model,
    onWarning,
  })
  const record = useRecordStudyLog()
  usePresenceHeartbeat(timer.state === 'running')
  // 플래너에서 "바로 시작"으로 오면 ?subject=과목ID 로 미리 골라 둔다
  const [searchParams] = useSearchParams()
  const [subjectId, setSubjectId] = useState<number | undefined>(() => Number(searchParams.get('subject')) || undefined)

  // 50분마다 스트레칭 알림
  useEffect(() => {
    if (timer.state !== 'running') return
    const block = Math.floor(timer.elapsed / BREAK_EVERY_SECONDS)
    if (block > lastBreakRef.current) {
      lastBreakRef.current = block
      toast.info('50분 동안 집중했어요! 잠깐 일어나서 스트레칭해요 🙆', { duration: 10_000 })
    }
  }, [timer.elapsed, timer.state])

  // 화상방에 내 상태 공유 (값이 바뀔 때만)
  const status = posture.result.status
  const sharedPosture: PostureStatus = timer.state === 'running' ? status : 'unknown'
  const elapsedMinute = Math.floor(timer.elapsed / 60)
  useEffect(() => {
    onStateChange?.({ timer: timer.state, posture: sharedPosture, elapsed: elapsedMinute * 60 })
  }, [onStateChange, timer.state, sharedPosture, elapsedMinute])

  const onChangeModel = (next: PoseModelChoice) => {
    setModel(next)
    try {
      localStorage.setItem(MODEL_STORAGE_KEY, next)
    } catch {
      // 무시
    }
  }

  const onStop = () => {
    const session = timer.stop()
    const stats = posture.takeSessionStats()
    lastBreakRef.current = 0
    warningCountsRef.current = {}
    if (!session) return
    if (session.focusSeconds < MIN_RECORD_SECONDS) {
      toast.info(`${MIN_RECORD_SECONDS}초 이상 집중해야 기록돼요.`)
      return
    }
    record.mutate(
      {
        studyId,
        startedAt: session.startedAt.toISOString(),
        endedAt: session.endedAt.toISOString(),
        focusSeconds: session.focusSeconds,
        postureWarnings: stats.warnings,
        postureScore: stats.score ?? undefined,
        postureIssues: stats.issueCounts,
        subjectId,
      },
      {
        onSuccess: (result) =>
          result.queued
            ? toast.info(`${formatDuration(session.focusSeconds)} 집중 기록을 이 기기에 보관했어요.`, {
                description: '인터넷이 연결되면 자동으로 올려요.',
              })
            : toast.success(
                `${formatDuration(session.focusSeconds)} 집중 기록을 저장했어요!` +
                  (stats.score !== null ? ` 자세 점수 ${stats.score}점` : ''),
              ),
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    )
  }

  const statusLabel = !active
    ? '대기 중'
    : timer.state === 'paused'
      ? '일시정지'
      : posture.calibrating
        ? '기준 자세 측정 중… 바르게 앉아 계세요'
        : !posture.modelReady
          ? '자세 인식 준비 중…'
          : status === 'good'
            ? '바른 자세 👍'
            : status === 'bad'
              ? '자세 교정 필요'
              : '인식 중'

  const issues = posture.result.issues
  const notVisible = active && posture.modelReady && status === 'unknown' && !posture.calibrating

  return (
    <Card className="space-y-5">
      <div className={clsx('relative overflow-hidden rounded-xl bg-slate-900', showPreview ? 'aspect-video' : 'h-0')}>
        {/* 미리보기를 숨겨도 video 엘리먼트는 있어야 자세 인식이 동작한다 */}
        <video ref={camera.videoRef} muted playsInline className="size-full -scale-x-100 object-cover" />
        {showPreview && active && <PoseOverlay landmarks={posture.landmarks} status={status} />}
        {showPreview && !active && (
          <div className="absolute inset-0 flex flex-col items-center justify-center gap-1 text-center text-sm text-slate-300">
            <span className="text-3xl">📷</span>
            시작하면 카메라가 켜지고 자세 인식을 시작해요
            <span className="text-xs text-slate-500">영상은 서버로 전송되지 않고 브라우저 안에서만 분석해요</span>
          </div>
        )}
      </div>

      <div className="text-center">
        <p className="font-mono text-5xl font-bold tracking-tight text-slate-900 tabular-nums">
          {formatClock(timer.elapsed)}
        </p>
        <div
          className={clsx(
            'mx-auto mt-3 inline-flex items-center gap-2 rounded-full px-3 py-1 text-sm font-semibold',
            status === 'good' && active && 'bg-emerald-50 text-emerald-700',
            status === 'bad' && active && 'bg-rose-50 text-rose-700',
            (status === 'unknown' || !active) && 'bg-slate-100 text-slate-600',
          )}
        >
          <span
            className={clsx(
              'size-2 rounded-full',
              status === 'good' && active ? 'bg-emerald-500' : status === 'bad' && active ? 'bg-rose-500' : 'bg-slate-400',
            )}
          />
          {statusLabel}
        </div>
        {active && (issues.length > 0 || notVisible) && (
          <ul className="mt-2 space-y-0.5 text-sm text-slate-500">
            {notVisible ? (
              <li>{ISSUE_MESSAGES.NOT_VISIBLE}</li>
            ) : (
              issues.map((issue) => <li key={issue}>{ISSUE_MESSAGES[issue]}</li>)
            )}
          </ul>
        )}
        {active && timer.state === 'running' && posture.modelReady && (posture.quality !== null || posture.distanceCm !== null) && (
          <div className="mt-3 flex flex-wrap items-center justify-center gap-x-4 gap-y-1 text-xs text-slate-500">
            {posture.quality !== null && (
              <span>
                자세 품질{' '}
                <b className={clsx('text-sm tabular-nums', posture.quality >= 80 ? 'text-emerald-600' : posture.quality >= 60 ? 'text-amber-600' : 'text-rose-600')}>
                  {posture.quality}
                </b>
              </span>
            )}
            {posture.distanceCm !== null && (
              <span title="카메라 화각을 65°로 가정한 대략적인 값이에요">
                화면까지 약 <b className={clsx('tabular-nums', posture.distanceCm < 45 ? 'text-rose-600' : 'text-slate-700')}>{posture.distanceCm}cm</b>
                <span className="text-slate-400"> (권장 50~70)</span>
              </span>
            )}
            <span className="text-brand-500">
              <QualitySparkline values={posture.timeline} />
            </span>
          </div>
        )}
        <p className="mt-2 text-xs text-slate-400">
          이번 세션 자세 경고 {posture.warnings}회{posture.personalized && ' · 내 체형에 맞춘 기준 사용 중'}
        </p>
      </div>

      {(camera.error || posture.error) && (
        <p className="rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">{camera.error ?? posture.error}</p>
      )}

      <SubjectPicker value={subjectId} onChange={setSubjectId} disabled={record.isPending} />

      <div className="flex flex-wrap justify-center gap-2">
        {timer.state === 'idle' && (
          <Button size="lg" onClick={timer.start} loading={record.isPending}>
            집중 시작
          </Button>
        )}
        {timer.state === 'running' && (
          <Button size="lg" variant="secondary" onClick={timer.pause}>
            일시정지
          </Button>
        )}
        {timer.state === 'paused' && (
          <Button size="lg" variant="secondary" onClick={timer.resume}>
            다시 시작
          </Button>
        )}
        {active && (
          <Button size="lg" onClick={onStop}>
            종료하고 저장
          </Button>
        )}
      </div>

      <div className="flex flex-wrap items-center justify-center gap-3 border-t border-slate-100 pt-4 text-sm">
        {active && (
          <Button variant="ghost" size="sm" onClick={posture.calibrate} disabled={!posture.modelReady || posture.calibrating}>
            {posture.calibrated ? '✓ 기준 자세 다시 잡기' : '바른 자세를 기준으로 잡기'}
          </Button>
        )}
        {posture.calibrated && !active && (
          <Button variant="ghost" size="sm" onClick={posture.clearCalibration}>
            기준 자세 초기화
          </Button>
        )}
        <label className="flex items-center gap-1.5 text-slate-600">
          <input type="checkbox" checked={sound} onChange={(e) => setSound(e.target.checked)} />
          경고음
        </label>
        <label className="flex items-center gap-1.5 text-slate-600">
          인식 모델
          <Select
            className="w-auto py-1 text-xs"
            value={model}
            onChange={(e) => onChangeModel(e.target.value as PoseModelChoice)}
          >
            <option value="auto">자동 (기기 성능에 맞춤)</option>
            <option value="lite">가볍게 (빠름)</option>
            <option value="full">정확하게 (무거움)</option>
          </Select>
        </label>
        {active && posture.modelReady && posture.inferenceMs !== null && (
          <span className="text-xs text-slate-400" title="한 번 자세를 분석하는 데 걸리는 시간">
            {posture.activeModel === 'full' ? '정확' : '가벼움'} 모델 · {posture.inferenceMs}ms
          </span>
        )}
      </div>
    </Card>
  )
}
