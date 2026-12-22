import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { ReactQueryDevtools } from '@tanstack/react-query-devtools'
import axios from 'axios'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { RouterProvider } from 'react-router'
import { Toaster } from 'sonner'
import { refreshAccessToken } from './api/client'
import './index.css'
import { router } from './router'
import { lastMember, useAuthStore } from './stores/auth'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      // 401/403/404 는 재시도해도 결과가 같으므로 재시도하지 않는다
      retry: (failureCount, error) => {
        const status = axios.isAxiosError(error) ? error.response?.status : undefined
        if (status && status >= 400 && status < 500) return false
        return failureCount < 2
      },
      refetchOnWindowFocus: false,
    },
  },
})

// 새로고침 시 Access Token(메모리)은 사라지므로, HttpOnly 쿠키의 Refresh Token 으로 로그인 상태를 복구한다
// 연결이 없어 확인하지 못했으면(응답 없음) 이 기기의 마지막 로그인으로 오프라인 모드 → 연결되면 다시 확인 (OfflineSync)
refreshAccessToken().catch((e) => {
  const member = lastMember()
  if (axios.isAxiosError(e) && !e.response && member) useAuthStore.getState().setOffline(member)
  else useAuthStore.getState().clear()
})

// PWA: 운영 빌드에서만 서비스 워커 등록 (개발 중에는 캐시가 HMR 을 방해하므로 끔)
if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => undefined)
  })
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
      <Toaster position="top-center" richColors />
      <ReactQueryDevtools buttonPosition="bottom-left" />
    </QueryClientProvider>
  </StrictMode>,
)
