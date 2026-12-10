import { useCallback, useEffect, useRef, useState } from 'react'

export type TimerState = 'idle' | 'running' | 'paused'

export interface FocusSession {
  startedAt: Date
  endedAt: Date
  focusSeconds: number
}

/**
 * 집중 타이머: 일시정지한 시간은 집중 시간에서 제외한다.
 * setInterval 누적이 아닌 실제 시각 차이로 계산해서, 탭이 백그라운드여도 시간이 밀리지 않는다.
 */
export function useFocusTimer() {
  const [state, setState] = useState<TimerState>('idle')
  const [elapsed, setElapsed] = useState(0)

  const startedAtRef = useRef<Date | null>(null)
  const accumulatedMsRef = useRef(0)
  const runningSinceRef = useRef<number | null>(null)

  const currentMs = () =>
    accumulatedMsRef.current + (runningSinceRef.current ? Date.now() - runningSinceRef.current : 0)

  useEffect(() => {
    if (state !== 'running') return
    const id = window.setInterval(() => setElapsed(Math.floor(currentMs() / 1000)), 500)
    return () => window.clearInterval(id)
  }, [state])

  const start = useCallback(() => {
    startedAtRef.current = new Date()
    accumulatedMsRef.current = 0
    runningSinceRef.current = Date.now()
    setElapsed(0)
    setState('running')
  }, [])

  const pause = useCallback(() => {
    if (runningSinceRef.current) {
      accumulatedMsRef.current += Date.now() - runningSinceRef.current
      runningSinceRef.current = null
    }
    setState('paused')
  }, [])

  const resume = useCallback(() => {
    runningSinceRef.current = Date.now()
    setState('running')
  }, [])

  /** 세션을 끝내고 기록할 값을 돌려준다 */
  const stop = useCallback((): FocusSession | null => {
    const startedAt = startedAtRef.current
    if (!startedAt) return null
    const focusSeconds = Math.floor(currentMs() / 1000)
    startedAtRef.current = null
    accumulatedMsRef.current = 0
    runningSinceRef.current = null
    setElapsed(0)
    setState('idle')
    return { startedAt, endedAt: new Date(), focusSeconds }
  }, [])

  return { state, elapsed, start, pause, resume, stop }
}
