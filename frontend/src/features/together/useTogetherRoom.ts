import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useRef, useState } from 'react'
import { api, refreshAccessToken } from '@/api/client'
import { keys } from '@/api/queries'
import type { TogetherState } from '@/api/types'
import { createSseParser } from '@/lib/sse'
import { useAuthStore } from '@/stores/auth'

export type RoomStatus = 'connecting' | 'live' | 'reconnecting' | 'denied'

const MAX_BACKOFF_MS = 30_000

/**
 * 함께 집중 방에 들어가 있기 (GET + SSE).
 * 연결돼 있는 동안 "방에 있는 사람"으로 보이고, 상태가 바뀔 때마다 `state` 이벤트로 전체 상태가 온다.
 * 서버가 연결을 정상적으로 닫으면(30분마다, 배포 직전) 1초 뒤 조용히 다시 연결하고,
 * 오류로 끊기면 "다시 연결하는 중"을 보이며 1초, 2초, 4초 … (최대 30초) 간격으로 다시 시도한다.
 * serverNow(): 서버 시계 기준 지금 (내 컴퓨터 시계가 틀려도 모두 같은 순간에 라운드가 바뀌게)
 */
export function useTogetherRoom(studyId: number) {
  const queryClient = useQueryClient()
  const [state, setState] = useState<TogetherState | null>(null)
  const [status, setStatus] = useState<RoomStatus>('connecting')
  const [error, setError] = useState<string | null>(null)
  const offsetRef = useRef<number | null>(null)

  const apply = useCallback(
    (next: TogetherState) => {
      // 서버 시계 - 내 시계. 전달이 늦을수록 값이 작게 나오므로 지금까지의 가장 큰 값을 쓴다
      // (내 컴퓨터 시계를 바꾼 경우처럼 1분 넘게 달라지면 새로 맞춘다)
      const sample = next.serverTime - Date.now()
      const current = offsetRef.current
      if (current === null || sample > current || current - sample > 60_000) offsetRef.current = sample
      setState(next)
      queryClient.setQueryData(keys.together(studyId), next)
    },
    [queryClient, studyId],
  )

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller

    const open = (token: string | null) =>
      fetch(`${api.defaults.baseURL}/studies/${studyId}/together/stream`, {
        credentials: 'include',
        signal,
        headers: {
          Accept: 'text/event-stream, application/problem+json',
          ...(token ? { Authorization: `Bearer ${token}` } : {}),
        },
      })

    const run = async () => {
      let attempt = 0
      while (!signal.aborted) {
        let closedCleanly = false
        let received = false
        try {
          let response = await open(useAuthStore.getState().accessToken)
          if (response.status === 401) response = await open(await refreshAccessToken())
          if (response.status === 403 || response.status === 404) {
            const problem = await response.json().catch(() => null)
            setError(problem?.detail ?? '이 스터디의 멤버만 들어올 수 있어요.')
            setStatus('denied')
            return
          }
          if (!response.ok || !response.body) throw new Error(`stream ${response.status}`)
          const reader = response.body.pipeThrough(new TextDecoderStream()).getReader()
          const parse = createSseParser()
          for (;;) {
            const { value, done } = await reader.read()
            if (done) {
              closedCleanly = received // 상태를 받은 뒤 서버가 정상적으로 닫음
              break
            }
            for (const e of parse(value)) {
              if (e.event === 'state') {
                received = true
                attempt = 0
                setStatus('live')
                apply(JSON.parse(e.data) as TogetherState)
              }
            }
          }
        } catch {
          // 끊김: 아래에서 잠시 뒤 다시 연결
        }
        if (signal.aborted) return
        let wait = 1000
        if (!closedCleanly) {
          setStatus('reconnecting')
          wait = Math.min(MAX_BACKOFF_MS, 1000 * 2 ** Math.min(attempt, 5))
          attempt += 1
        }
        await new Promise((resolve) => {
          const timer = window.setTimeout(resolve, wait)
          signal.addEventListener('abort', () => {
            window.clearTimeout(timer)
            resolve(undefined)
          })
        })
      }
    }
    void run()
    return () => controller.abort()
  }, [studyId, apply])

  const serverNow = useCallback(() => Date.now() + (offsetRef.current ?? 0), [])
  /** 서버 시계의 시각을 내 시계의 시각으로 */
  const toLocal = useCallback((serverTime: number) => serverTime - (offsetRef.current ?? 0), [])

  return { state, status, error, apply, serverNow, toLocal }
}
