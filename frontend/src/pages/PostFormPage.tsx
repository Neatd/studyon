import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { getErrorMessage } from '@/api/client'
import { useCreatePost, useUpdatePost } from '@/api/mutations'
import { postQuery } from '@/api/queries'
import { Button, Card, Field, Input, PageHeader, PageLoader, Textarea } from '@/components/ui'

const schema = z.object({
  title: z.string().trim().min(1, '제목을 입력해주세요.').max(100),
  content: z.string().trim().min(1, '내용을 입력해주세요.').max(10000),
})
type FormValues = z.infer<typeof schema>

/** /studies/:studyId/posts/new (작성) 와 /posts/:postId/edit (수정) */
export default function PostFormPage() {
  const params = useParams()
  const postId = params.postId ? Number(params.postId) : undefined
  const isEdit = postId !== undefined
  const navigate = useNavigate()

  const post = useQuery({ ...postQuery(postId ?? 0), enabled: isEdit })
  const studyId = isEdit ? (post.data?.studyId ?? 0) : Number(params.studyId)
  const create = useCreatePost(studyId)
  const update = useUpdatePost(postId ?? 0)
  const mutation = isEdit ? update : create

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<FormValues>({ resolver: zodResolver(schema), defaultValues: { title: '', content: '' } })

  useEffect(() => {
    if (post.data) reset({ title: post.data.title, content: post.data.content })
  }, [post.data, reset])

  if (isEdit && post.isPending) return <PageLoader />

  const onSubmit = handleSubmit((values) =>
    mutation.mutate(values, {
      onSuccess: (saved) => {
        toast.success(isEdit ? '글을 수정했어요.' : '글을 등록했어요.')
        navigate(`/posts/${saved.id}`, { replace: true })
      },
    }),
  )

  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader title={isEdit ? '글 수정' : '글쓰기'} description={post.data?.studyName} />
      <Card>
        <form onSubmit={onSubmit} className="space-y-5" noValidate>
          <Field label="제목" error={errors.title?.message}>
            <Input aria-invalid={!!errors.title} {...register('title')} />
          </Field>
          <Field label="내용" error={errors.content?.message}>
            <Textarea className="min-h-64" aria-invalid={!!errors.content} {...register('content')} />
          </Field>
          {mutation.isError && (
            <p className="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700">{getErrorMessage(mutation.error)}</p>
          )}
          <div className="flex justify-end gap-2">
            <Button type="button" variant="ghost" onClick={() => navigate(-1)}>
              취소
            </Button>
            <Button type="submit" loading={mutation.isPending}>
              {isEdit ? '저장' : '등록'}
            </Button>
          </div>
        </form>
      </Card>
    </div>
  )
}
