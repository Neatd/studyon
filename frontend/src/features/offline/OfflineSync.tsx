import { useQueryClient } from '@tanstack/react-query'
import axios from 'axios'
import { useCallback, useEffect } from 'react'
import { Link } from 'react-router'
import { toast } from 'sonner'
import { api, refreshAccessToken } from '@/api/client'
import { flushOutbox } from '@/lib/outbox'
import { useOnline, usePendingLogs } from './hooks'
import { useAuthStore } from '@/stores/auth'

const RETRY_MS = 60_000

/**
 * 연결 상태를 보여 주고, 연결되면 (1) 오프라인으로 연 경우 로그인을 다시 확인하고 (2) 보관한 기록을 올린다.
 * 연결된 것처럼 보여도 실제로는 안 될 수 있어, 남아 있으면 1분마다 다시 시도한다.
 */
export function OfflineSync() {
  const status = useAuthStore((s) => s.status)
  const memberId = useAuthStore((s) => s.member?.id)
  const online = useOnline()
  const pending = usePendingLogs(memberId)
  const queryClient = useQueryClient()

  // 오프라인으로 열었다가 연결됨 → 쿠키로 다시 로그인. 로그인이 풀렸으면(응답 있음) 로그인 화면으로
  useEffect(() => {
    if (!online || status !== 'offline') return
    let retry: number | undefined
    const attempt = () =>
      refreshAccessToken().catch((e) => {
        if (axios.isAxiosError(e) && e.response) useAuthStore.getState().clear()
        else retry = window.setTimeout(attempt, RETRY_MS)
      })
    void attempt()
    return () => window.clearTimeout(retry)
  }, [online, status])

  const flush = useCallback(async () => {
    if (memberId === undefined) return
    const r = await flushOutbox(memberId, (body) => api.post('/study-logs', body))
    if (r.sent > 0) {
      toast.success(`이 기기에 보관한 집중 기록 ${r.sent}개를 올렸어요.`, { id: 'outbox-sent' })
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['study-logs'] }),
        queryClient.invalidateQueries({ queryKey: ['subjects', 'stats'] }),
        queryClient.invalidateQueries({ queryKey: ['rankings'] }),
      ])
    }
    if (r.rejected > 0) toast.error(`보관한 기록 ${r.rejected}개는 서버가 받지 않아 지웠어요 (예: 그사이 나간 스터디의 기록).`)
  }, [memberId, queryClient])

  useEffect(() => {
    if (!online || status !== 'authenticated' || pending === 0) return
    void flush()
    const id = window.setInterval(() => void flush(), RETRY_MS)
    return () => window.clearInterval(id)
  }, [online, status, pending, flush])

  if (!online) {
    return (
      <div role="status" className="bg-amber-50 px-4 py-2 text-center text-sm text-amber-900">
        📴 오프라인이에요. <Link to="/focus" className="font-semibold underline">집중 모드</Link>는 그대로 쓸 수 있고, 기록은 이 기기에
        보관했다가 연결되면 올려요.
        {pending > 0 && <span className="ml-1 font-semibold">보관 중 {pending}개</span>}
      </div>
    )
  }
  if (pending > 0 && status === 'authenticated') {
    return (
      <div role="status" className="bg-brand-50 px-4 py-1.5 text-center text-xs text-brand-700">
        보관한 집중 기록 {pending}개를 올리는 중…
      </div>
    )
  }
  return null
}
