import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { api, getErrorMessage } from '@/api/client'
import { Button, Card, Field, Input } from '@/components/ui'

const forgotSchema = z.object({ email: z.email('이메일 형식이 아닙니다.') })

export function ForgotPasswordPage() {
  const mutation = useMutation({
    mutationFn: async (body: z.infer<typeof forgotSchema>) => {
      await api.post('/auth/password/forgot', body)
    },
  })
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({ resolver: zodResolver(forgotSchema) })

  return (
    <div className="mx-auto max-w-md pt-8">
      <h1 className="text-center text-2xl font-bold">비밀번호 찾기</h1>
      <Card className="mt-6">
        {mutation.isSuccess ? (
          <div className="space-y-3 text-center text-sm text-slate-600">
            <p className="text-3xl">📮</p>
            <p>
              가입된 이메일이라면 <b>비밀번호 재설정 링크</b>를 보냈어요.
              <br />
              메일함(스팸함 포함)을 확인해주세요. 링크는 30분 동안 유효해요.
            </p>
          </div>
        ) : (
          <form onSubmit={handleSubmit((v) => mutation.mutate(v))} className="space-y-4" noValidate>
            <p className="text-sm text-slate-500">가입한 이메일을 입력하면 비밀번호를 다시 설정할 수 있는 링크를 보내드려요.</p>
            <Field label="이메일" error={errors.email?.message}>
              <Input type="email" autoComplete="email" {...register('email')} />
            </Field>
            {mutation.isError && <p className="text-sm text-rose-600">{getErrorMessage(mutation.error)}</p>}
            <Button type="submit" className="w-full" size="lg" loading={mutation.isPending}>
              재설정 링크 받기
            </Button>
          </form>
        )}
      </Card>
      <p className="mt-6 text-center text-sm">
        <Link to="/login" className="font-semibold text-brand-600 hover:underline">
          로그인으로 돌아가기
        </Link>
      </p>
    </div>
  )
}

const resetSchema = z
  .object({
    newPassword: z.string().min(8, '8자 이상 입력해주세요.').max(64),
    confirm: z.string(),
  })
  .refine((v) => v.newPassword === v.confirm, { message: '비밀번호가 서로 달라요.', path: ['confirm'] })

export function ResetPasswordPage() {
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const navigate = useNavigate()
  const mutation = useMutation({
    mutationFn: async (newPassword: string) => {
      await api.post('/auth/password/reset', { token, newPassword })
    },
    onSuccess: () => {
      toast.success('비밀번호를 바꿨어요. 새 비밀번호로 로그인해주세요.')
      navigate('/login', { replace: true })
    },
  })
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({ resolver: zodResolver(resetSchema) })

  return (
    <div className="mx-auto max-w-md pt-8">
      <h1 className="text-center text-2xl font-bold">새 비밀번호 설정</h1>
      <Card className="mt-6">
        {!token ? (
          <p className="text-center text-sm text-slate-600">
            링크가 올바르지 않아요.{' '}
            <Link to="/forgot-password" className="font-semibold text-brand-600 underline">
              다시 요청하기
            </Link>
          </p>
        ) : (
          <form onSubmit={handleSubmit((v) => mutation.mutate(v.newPassword))} className="space-y-4" noValidate>
            <Field label="새 비밀번호" error={errors.newPassword?.message}>
              <Input type="password" autoComplete="new-password" {...register('newPassword')} />
            </Field>
            <Field label="새 비밀번호 확인" error={errors.confirm?.message}>
              <Input type="password" autoComplete="new-password" {...register('confirm')} />
            </Field>
            {mutation.isError && (
              <p className="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700">
                {getErrorMessage(mutation.error)}{' '}
                <Link to="/forgot-password" className="underline">
                  다시 요청하기
                </Link>
              </p>
            )}
            <Button type="submit" className="w-full" size="lg" loading={mutation.isPending}>
              비밀번호 변경
            </Button>
          </form>
        )}
      </Card>
    </div>
  )
}
