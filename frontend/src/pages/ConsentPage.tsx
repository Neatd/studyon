import { useState } from 'react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useConsent } from '@/api/mutations'
import { EMPTY_CONSENT, requiredConsentGiven } from '@/components/consent'
import { ConsentFields } from '@/components/ConsentFields'
import { Button, Card } from '@/components/ui'

/** 소셜 로그인으로 처음 가입했거나, 약관이 바뀐 회원이 거치는 동의 화면 */
export default function ConsentPage() {
  const [consent, setConsent] = useState(EMPTY_CONSENT)
  const mutation = useConsent()
  const navigate = useNavigate()

  const onSubmit = () =>
    mutation.mutate(consent, {
      onSuccess: (member) => {
        toast.success('환영해요! 이제 StudyOn 을 이용할 수 있어요.')
        // 관심 분야가 없으면(소셜 첫 가입) 온보딩으로
        navigate(member.interests.length === 0 ? '/onboarding' : '/', { replace: true })
      },
      onError: (e) => toast.error(getErrorMessage(e)),
    })

  return (
    <div className="mx-auto max-w-md pt-8">
      <h1 className="text-center text-2xl font-bold">서비스 이용 동의</h1>
      <p className="mt-2 text-center text-sm text-slate-500">StudyOn 을 시작하기 전에 약관을 확인해주세요.</p>
      <Card className="mt-6 space-y-4">
        <ConsentFields value={consent} onChange={setConsent} />
        <Button className="w-full" size="lg" disabled={!requiredConsentGiven(consent)} loading={mutation.isPending} onClick={onSubmit}>
          동의하고 시작하기
        </Button>
      </Card>
    </div>
  )
}
