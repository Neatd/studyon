import { useEffect, useRef } from 'react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { refreshAccessToken } from '@/api/client'
import { PageLoader } from '@/components/ui'

/**
 * 소셜 로그인 완료 후 백엔드가 보내주는 화면.
 * 토큰은 URL 로 받지 않고, 백엔드가 심어준 HttpOnly 쿠키로 Access Token 을 받아온다.
 */
export default function OAuthCallbackPage() {
  const navigate = useNavigate()
  const started = useRef(false)

  useEffect(() => {
    if (started.current) return
    started.current = true
    refreshAccessToken()
      .then(() => navigate('/', { replace: true }))
      .catch(() => {
        toast.error('소셜 로그인에 실패했어요. 다시 시도해주세요.')
        navigate('/login', { replace: true })
      })
  }, [navigate])

  return <PageLoader />
}
