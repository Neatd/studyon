import { useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { api } from '@/api/client'
import { keys } from '@/api/queries'

const INTERVAL_MS = 30_000

/** 집중 타이머가 도는 동안 30초마다 "공부 중" 신호를 보낸다. 멈추면 바로 "끝" 신호. */
export function usePresenceHeartbeat(studying: boolean) {
  const queryClient = useQueryClient()

  useEffect(() => {
    const send = (value: boolean) =>
      api
        .post('/presence/heartbeat', { studying: value })
        .then(() => queryClient.invalidateQueries({ queryKey: keys.presence }))
        .catch(() => undefined) // 실패해도 공부 흐름을 방해하지 않는다

    if (!studying) return
    send(true)
    const timer = window.setInterval(() => send(true), INTERVAL_MS)
    return () => {
      window.clearInterval(timer)
      send(false)
    }
  }, [studying, queryClient])
}
