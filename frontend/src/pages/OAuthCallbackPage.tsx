import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { refreshAccessToken } from '@/api/client'
import { PageLoader } from '@/components/ui'
import { TwoFactorStep } from '@/features/security/TwoFactorStep'

/** 2단계 인증이 켜진 계정이면 백엔드가 쿠키 대신 #challenge=... 로 돌려보낸다 */
function readChallenge(): string | null {
  const hash = new URLSearchParams(window.location.hash.slice(1))
  return hash.get('challenge')
}

/**
 * 소셜 로그인 완료 후 백엔드가 보내주는 화면.
 * 토큰은 URL 로 받지 않고, 백엔드가 심어준 HttpOnly 쿠키로 Access Token 을 받아온다.
 */
export default function OAuthCallbackPage() {
  const navigate = useNavigate()
  const started = useRef(false)
  const [challenge] = useState(readChallenge)

  useEffect(() => {
    if (challenge) {
      // 일회용 값이라도 주소창·방문 기록에 남기지 않는다
      window.history.replaceState(null, '', window.location.pathname)
      return
    }
    if (started.current) return
    started.current = true
    refreshAccessToken()
      .then(() => navigate('/', { replace: true }))
      .catch(() => {
        toast.error('소셜 로그인에 실패했어요. 다시 시도해주세요.')
        navigate('/login', { replace: true })
      })
  }, [navigate, challenge])

  if (challenge) {
    return (
      <div className="mx-auto max-w-md pt-8">
        <h1 className="text-center text-2xl font-bold">로그인</h1>
        <TwoFactorStep challenge={challenge} onDone={() => navigate('/', { replace: true })} onRestart={() => navigate('/login', { replace: true })} />
      </div>
    )
  }
  return <PageLoader />
}
