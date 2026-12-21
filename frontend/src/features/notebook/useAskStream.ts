import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useRef, useState } from 'react'
import { toast } from 'sonner'
import { api, refreshAccessToken } from '@/api/client'
import { keys } from '@/api/queries'
import type { NotebookChatMessage } from '@/api/types'
import { createSseParser } from '@/lib/sse'
import { useAuthStore } from '@/stores/auth'

class StreamError extends Error {}

/**
 * 자료에 질문하기 — 답변을 글자가 만들어지는 대로 보여준다 (POST + SSE).
 * - 서버가 보내는 `delta` 를 이어 붙여 streamText 로, 끝나면 `done` 의 최종 답변(인용 검증됨)으로 바꾼다
 * - stop(): 연결을 끊으면 서버도 생성을 멈추고 거기까지를 저장한다
 * - 토큰이 만료됐으면 한 번 갱신하고 다시 시도
 */
export function useAskStream(notebookId: number) {
  const queryClient = useQueryClient()
  const [isPending, setPending] = useState(false)
  const [streamText, setStreamText] = useState<string | null>(null)
  const abortRef = useRef<AbortController | null>(null)

  const ask = useCallback(
    async (question: string, tutor = false) => {
      if (abortRef.current) return
      const controller = new AbortController()
      abortRef.current = controller
      setPending(true)
      setStreamText('')
      const messagesKey = keys.notebookMessages(notebookId)
      await queryClient.cancelQueries({ queryKey: messagesKey })
      queryClient.setQueryData<NotebookChatMessage[]>(messagesKey, (old = []) => [
        ...old,
        { id: -Date.now(), role: 'USER', content: question, citations: [], generatedBy: null, createdAt: new Date().toISOString() },
      ])

      const open = (token: string | null) =>
        fetch(`${api.defaults.baseURL}/notebooks/${notebookId}/messages/stream`, {
          method: 'POST',
          credentials: 'include',
          signal: controller.signal,
          headers: {
            'Content-Type': 'application/json',
            Accept: 'text/event-stream, application/problem+json',
            ...(token ? { Authorization: `Bearer ${token}` } : {}),
          },
          body: JSON.stringify({ question, tutor }),
        })

      try {
        let response = await open(useAuthStore.getState().accessToken)
        if (response.status === 401) response = await open(await refreshAccessToken())
        if (!response.ok || !response.body) {
          const problem = await response.json().catch(() => null)
          throw new StreamError(problem?.detail ?? '답변을 받지 못했어요. 잠시 후 다시 시도해 주세요.')
        }
        const reader = response.body.pipeThrough(new TextDecoderStream()).getReader()
        const parse = createSseParser()
        for (;;) {
          const { value, done } = await reader.read()
          if (done) break
          for (const e of parse(value)) {
            if (e.event === 'delta') {
              const { t } = JSON.parse(e.data) as { t: string }
              setStreamText((prev) => (prev ?? '') + t)
            } else if (e.event === 'done') {
              const message = JSON.parse(e.data) as NotebookChatMessage
              queryClient.setQueryData<NotebookChatMessage[]>(messagesKey, (old = []) => [...old, message])
            } else if (e.event === 'error') {
              throw new StreamError((JSON.parse(e.data) as { message?: string }).message ?? '답변을 만들지 못했어요.')
            }
          }
        }
      } catch (e) {
        if (!controller.signal.aborted) {
          toast.error(e instanceof StreamError ? e.message : '서버와 연결이 끊겼어요. 잠시 후 다시 시도해 주세요.')
        }
      } finally {
        abortRef.current = null
        setPending(false)
        setStreamText(null)
        // 저장된 기록(중지한 답변 포함)과 남은 AI 횟수 다시 읽기
        void queryClient.invalidateQueries({ queryKey: messagesKey })
        void queryClient.invalidateQueries({ queryKey: keys.notebook(notebookId) })
      }
    },
    [notebookId, queryClient],
  )

  const stop = useCallback(() => abortRef.current?.abort(), [])

  return { ask, stop, isPending, streamText }
}

export type AskStream = ReturnType<typeof useAskStream>
