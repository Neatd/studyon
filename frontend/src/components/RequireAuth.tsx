import { Navigate, Outlet, useLocation } from 'react-router'
import { useAuthStore } from '@/stores/auth'
import { PageLoader } from './ui'

/**
 * 로그인이 필요한 화면을 감싸는 라우트 가드
 * (기존 코드는 로그인 여부를 확인하지 않고 API 를 호출해서, 비로그인 상태면 화면이 비어 있었음)
 */
export function RequireAuth() {
  const status = useAuthStore((s) => s.status)
  const location = useLocation()

  if (status === 'loading') return <PageLoader />
  // offline: 연결이 없어 확인 못 했지만 이 기기의 마지막 로그인 — 화면은 열고, 서버가 필요한 부분만 비어 보임
  if (status === 'guest') {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  return <Outlet />
}
