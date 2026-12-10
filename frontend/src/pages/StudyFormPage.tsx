import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { Navigate, useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { getErrorMessage } from '@/api/client'
import { useCreateStudy, useUpdateStudy } from '@/api/mutations'
import { categoriesQuery, studyQuery } from '@/api/queries'
import type { CategoryCode } from '@/api/types'
import { Button, Card, Field, Input, PageHeader, PageLoader, Select, Textarea } from '@/components/ui'

const schema = z.object({
  name: z.string().trim().min(1, '스터디 이름을 입력해주세요.').max(50),
  description: z.string().trim().min(1, '소개를 입력해주세요.').max(1000),
  category: z.string().min(1),
  maxMembers: z.number({ error: '숫자를 입력해주세요.' }).int().min(2, '최소 2명').max(50, '최대 50명'),
})
type FormValues = z.infer<typeof schema>

/** /studies/new (개설) 와 /studies/:studyId/edit (수정) 에서 함께 사용 */
export default function StudyFormPage() {
  const { studyId } = useParams()
  const id = studyId ? Number(studyId) : undefined
  const isEdit = id !== undefined
  const navigate = useNavigate()

  const { data: categories = [] } = useQuery(categoriesQuery)
  const study = useQuery({ ...studyQuery(id ?? 0), enabled: isEdit })
  const create = useCreateStudy()
  const update = useUpdateStudy(id ?? 0)

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { name: '', description: '', category: 'IT_PROGRAMMING', maxMembers: 6 },
  })

  useEffect(() => {
    if (study.data) {
      reset({
        name: study.data.name,
        description: study.data.description,
        category: study.data.category.code,
        maxMembers: study.data.maxMembers,
      })
    }
  }, [study.data, reset])

  if (isEdit && study.isPending) return <PageLoader />
  if (isEdit && study.data && study.data.myRole !== 'LEADER') return <Navigate to={`/studies/${id}`} replace />

  const mutation = isEdit ? update : create
  const onSubmit = handleSubmit((values) =>
    mutation.mutate(
      { ...values, category: values.category as CategoryCode },
      {
        onSuccess: (saved) => {
          toast.success(isEdit ? '스터디를 수정했어요.' : '스터디를 개설했어요!')
          navigate(`/studies/${saved.id}`)
        },
      },
    ),
  )

  return (
    <div className="mx-auto max-w-2xl">
      <PageHeader title={isEdit ? '스터디 수정' : '스터디 만들기'} />
      <Card>
        <form onSubmit={onSubmit} className="space-y-5" noValidate>
          <Field label="스터디 이름" error={errors.name?.message}>
            <Input aria-invalid={!!errors.name} {...register('name')} />
          </Field>
          <div className="grid gap-5 sm:grid-cols-2">
            <Field label="카테고리">
              <Select {...register('category')}>
                {categories.map((c) => (
                  <option key={c.code} value={c.code}>
                    {c.label}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="정원" error={errors.maxMembers?.message} hint="2~50명">
              <Input type="number" aria-invalid={!!errors.maxMembers} {...register('maxMembers', { valueAsNumber: true })} />
            </Field>
          </div>
          <Field label="소개" error={errors.description?.message}>
            <Textarea
              placeholder="어떤 스터디인지, 진행 방식은 어떤지 적어주세요."
              aria-invalid={!!errors.description}
              {...register('description')}
            />
          </Field>
          {mutation.isError && (
            <p className="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700">{getErrorMessage(mutation.error)}</p>
          )}
          <div className="flex justify-end gap-2">
            <Button type="button" variant="ghost" onClick={() => navigate(-1)}>
              취소
            </Button>
            <Button type="submit" loading={mutation.isPending}>
              {isEdit ? '저장' : '개설하기'}
            </Button>
          </div>
        </form>
      </Card>
    </div>
  )
}
