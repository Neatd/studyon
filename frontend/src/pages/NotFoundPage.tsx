import { EmptyState, LinkButton } from '@/components/ui'

export default function NotFoundPage() {
  return (
    <div className="py-16">
      <EmptyState
        title="페이지를 찾을 수 없어요"
        description="주소가 바뀌었거나 삭제된 페이지예요."
        action={<LinkButton to="/">홈으로</LinkButton>}
      />
    </div>
  )
}
