import { useQuery } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { ReportButton } from '@/features/report/ReportButton'
import { useDeletePost } from '@/api/mutations'
import { postQuery } from '@/api/queries'
import { Button, Card, EmptyState, LinkButton, PageLoader } from '@/components/ui'
import { formatDateTime } from '@/lib/format'

export default function PostDetailPage() {
  const postId = Number(useParams().postId)
  const navigate = useNavigate()
  const { data: post, isPending, error } = useQuery(postQuery(postId))
  const remove = useDeletePost(postId, post?.studyId ?? 0)

  if (isPending) return <PageLoader />
  if (!post) return <EmptyState title={getErrorMessage(error, '글을 찾을 수 없어요')} />

  const onDelete = () => {
    if (!window.confirm('글을 삭제할까요?')) return
    remove.mutate(undefined, {
      onSuccess: () => {
        toast.success('글을 삭제했어요.')
        navigate(`/studies/${post.studyId}`, { replace: true })
      },
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }

  return (
    <div className="mx-auto max-w-3xl">
      <Link to={`/studies/${post.studyId}`} className="text-sm font-medium text-brand-600 hover:underline">
        ← {post.studyName}
      </Link>
      <Card className="mt-3 p-6 sm:p-8">
        <h1 className="text-2xl font-bold text-slate-900">{post.title}</h1>
        <p className="mt-2 text-sm text-slate-400">
          {post.author.nickname} · {formatDateTime(post.createdAt)}
          {post.updatedAt !== post.createdAt && ' (수정됨)'}
        </p>
        <div className="mt-6 whitespace-pre-wrap leading-relaxed text-slate-700">{post.content}</div>
        <div className="mt-8 flex flex-wrap justify-end gap-2 border-t border-slate-100 pt-4">
          {!post.editable && <ReportButton targetType="POST" targetId={post.id} />}
        {(post.editable || post.deletable) && (
          <>
            {post.editable && (
              <LinkButton to={`/posts/${post.id}/edit`} variant="secondary" size="sm">
                수정
              </LinkButton>
            )}
            {post.deletable && (
              <Button variant="ghost" size="sm" className="text-rose-600" onClick={onDelete} loading={remove.isPending}>
                삭제
              </Button>
            )}
          </>
        )}
        </div>
      </Card>
    </div>
  )
}
