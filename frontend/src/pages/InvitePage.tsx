import { useQuery } from '@tanstack/react-query'
import { useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useJoinByInvite } from '@/api/mutations'
import { inviteQuery } from '@/api/queries'
import { Badge, Button, Card, EmptyState, LinkButton, PageLoader } from '@/components/ui'
import { useAuthStore } from '@/stores/auth'

/** 초대 링크 /invite/:code — 비로그인도 미리보기, 로그인하면 바로 가입 */
export default function InvitePage() {
  const code = useParams().code ?? ''
  const navigate = useNavigate()
  const status = useAuthStore((s) => s.status)
  const { data: study, isPending, isError } = useQuery(inviteQuery(code))
  const join = useJoinByInvite()

  if (isPending || status === 'loading') return <PageLoader />
  if (isError || !study) {
    return (
      <EmptyState
        title="초대 링크가 올바르지 않거나 만료되었어요"
        description="스터디원에게 새 링크를 요청해주세요."
        action={<LinkButton to="/studies">스터디 둘러보기</LinkButton>}
      />
    )
  }

  const here = `/invite/${code}`
  const onJoin = () =>
    join.mutate(code, {
      onSuccess: (detail) => {
        toast.success(`'${detail.name}'에 가입했어요!`)
        navigate(`/studies/${detail.id}`, { replace: true })
      },
      onError: (e) => {
        // 이미 가입했다면 스터디로 바로 보낸다
        if (getErrorMessage(e).includes('이미 가입')) navigate(`/studies/${study.id}`, { replace: true })
        else toast.error(getErrorMessage(e))
      },
    })

  return (
    <div className="mx-auto max-w-md pt-8 text-center">
      <p className="text-4xl">💌</p>
      <h1 className="mt-3 text-2xl font-bold">스터디에 초대받았어요</h1>
      <Card className="mt-6 space-y-3 text-left">
        <Badge>{study.category.label}</Badge>
        <p className="text-xl font-bold">{study.name}</p>
        <p className="whitespace-pre-line text-sm text-slate-600">{study.description}</p>
        <p className="text-xs text-slate-400">
          스터디장 {study.leader.nickname} · 멤버 {study.memberCount}/{study.maxMembers}명
        </p>
        {status === 'authenticated' ? (
          <Button className="w-full" size="lg" onClick={onJoin} loading={join.isPending} disabled={study.full}>
            {study.full ? '정원이 가득 찼어요' : '초대 수락하고 가입하기'}
          </Button>
        ) : (
          <div className="space-y-2">
            <LinkButton to="/signup" state={{ from: here }} className="w-full" size="lg">
              가입하고 함께하기
            </LinkButton>
            <LinkButton to="/login" state={{ from: here }} className="w-full" variant="secondary">
              이미 계정이 있어요
            </LinkButton>
          </div>
        )}
      </Card>
    </div>
  )
}
