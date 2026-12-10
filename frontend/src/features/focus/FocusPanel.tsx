import { clsx } from 'clsx'
import { useCallback, useState } from 'react'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useRecordStudyLog } from '@/api/mutations'
import { Button, Card } from '@/components/ui'
import { formatClock, formatDuration } from '@/lib/format'
import { ISSUE_MESSAGES } from '../posture/postureRules'
import { useCamera } from '../posture/useCamera'
import { usePostureDetector } from '../posture/usePostureDetector'
import { useFocusTimer } from './useFocusTimer'

const MIN_RECORD_SECONDS = 30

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

/**
 * 집중 타이머 + 실시간 자세 감지 + 학습 기록 저장
 * 개인 집중 모드와 스터디 화상방에서 함께 사용한다.
 */
export function FocusPanel({ studyId, showPreview = true }: { studyId?: number; showPreview?: boolean }) {
  const timer = useFocusTimer()
  const active = timer.state !== 'idle'
  const camera = useCamera(active)
  const [sound, setSound] = useState(true)

  const onWarning = useCallback(() => {
    if (sound) beep()
    toast.warning('자세를 바르게 해주세요!', { id: 'posture-warning' })
  }, [sound])

  const posture = usePostureDetector(camera.videoRef, {
    enabled: active && camera.ready && timer.state === 'running',
    onWarning,
  })
  const record = useRecordStudyLog()

  const onStop = () => {
    const session = timer.stop()
    const warnings = posture.warnings
    posture.resetWarnings()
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
        postureWarnings: warnings,
      },
      {
        onSuccess: () => toast.success(`${formatDuration(session.focusSeconds)} 집중 기록을 저장했어요!`),
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    )
  }

  const status = posture.result.status
  const statusLabel = !active
    ? '대기 중'
    : timer.state === 'paused'
      ? '일시정지'
      : !posture.modelReady
        ? '자세 인식 준비 중…'
        : status === 'good'
          ? '바른 자세 👍'
          : status === 'bad'
            ? '자세 교정 필요'
            : '인식 중'

  return (
    <Card className="space-y-5">
      <div className={clsx('relative overflow-hidden rounded-xl bg-slate-900', showPreview ? 'aspect-video' : 'h-0')}>
        {/* 미리보기를 숨겨도 video 엘리먼트는 있어야 자세 인식이 동작한다 */}
        <video ref={camera.videoRef} muted playsInline className="size-full -scale-x-100 object-cover" />
        {showPreview && !active && (
          <div className="absolute inset-0 flex flex-col items-center justify-center gap-1 text-center text-sm text-slate-300">
            <span className="text-3xl">📷</span>
            시작하면 카메라가 켜지고 자세 인식을 시작해요
            <span className="text-xs text-slate-500">영상은 서버로 전송되지 않고 브라우저 안에서만 분석돼요</span>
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
        {active && posture.result.issues.length > 0 && (
          <ul className="mt-2 space-y-0.5 text-sm text-slate-500">
            {posture.result.issues.map((issue) => (
              <li key={issue}>{ISSUE_MESSAGES[issue]}</li>
            ))}
          </ul>
        )}
        <p className="mt-2 text-xs text-slate-400">이번 세션 자세 경고 {posture.warnings}회</p>
      </div>

      {(camera.error || posture.error) && (
        <p className="rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">{camera.error ?? posture.error}</p>
      )}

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

      {active && (
        <div className="flex flex-wrap items-center justify-center gap-3 border-t border-slate-100 pt-4 text-sm">
          <Button variant="ghost" size="sm" onClick={posture.calibrate} disabled={!posture.modelReady}>
            {posture.calibrated ? '✓ 기준 자세 다시 잡기' : '지금 자세를 기준으로'}
          </Button>
          <label className="flex items-center gap-1.5 text-slate-600">
            <input type="checkbox" checked={sound} onChange={(e) => setSound(e.target.checked)} />
            경고음
          </label>
        </div>
      )}
    </Card>
  )
}
