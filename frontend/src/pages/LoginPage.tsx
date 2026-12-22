import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { getErrorMessage } from '@/api/client'
import { useLogin } from '@/api/mutations'
import { SocialLoginButtons } from '@/components/SocialLoginButtons'
import { isTwoFactorChallenge } from '@/api/types'
import { Button, Card, Field, Input } from '@/components/ui'
import { TwoFactorStep } from '@/features/security/TwoFactorStep'

const schema = z.object({
  email: z.email('이메일 형식이 아닙니다.'),
  password: z.string().min(1, '비밀번호를 입력해주세요.'),
})
type FormValues = z.infer<typeof schema>

export default function LoginPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from ?? '/'
  const login = useLogin()
  const [params] = useSearchParams()
  useEffect(() => {
    if (params.get('error') === 'oauth') toast.error('소셜 로그인에 실패했어요. 다시 시도해주세요.', { id: 'oauth-error' })
  }, [params])
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<FormValues>({ resolver: zodResolver(schema) })

  const [challenge, setChallenge] = useState<string | null>(null)
  const onSubmit = handleSubmit((values) =>
    login.mutate(values, {
      onSuccess: (data) => (isTwoFactorChallenge(data) ? setChallenge(data.challenge) : navigate(from, { replace: true })),
    }),
  )

  if (challenge) {
    return (
      <div className="mx-auto max-w-md pt-8">
        <h1 className="text-center text-2xl font-bold">로그인</h1>
        <TwoFactorStep
          challenge={challenge}
          onDone={() => navigate(from, { replace: true })}
          onRestart={() => {
            setChallenge(null)
            login.reset()
          }}
        />
      </div>
    )
  }

  return (
    <div className="mx-auto max-w-md pt-8">
      <h1 className="text-center text-2xl font-bold">로그인</h1>
      <p className="mt-2 text-center text-sm text-slate-500">오늘도 바른 자세로 집중해볼까요?</p>
      <Card className="mt-6">
        <form onSubmit={onSubmit} className="space-y-4" noValidate>
          <Field label="이메일" error={errors.email?.message}>
            <Input type="email" autoComplete="email" aria-invalid={!!errors.email} {...register('email')} />
          </Field>
          <Field label="비밀번호" error={errors.password?.message}>
            <Input type="password" autoComplete="current-password" aria-invalid={!!errors.password} {...register('password')} />
          </Field>
          <div className="-mt-2 text-right">
            <Link to="/forgot-password" className="text-xs text-slate-500 hover:underline">
              비밀번호를 잊으셨나요?
            </Link>
          </div>
          {login.isError && <p className="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700">{getErrorMessage(login.error)}</p>}
          <Button type="submit" className="w-full" size="lg" loading={login.isPending}>
            로그인
          </Button>
        </form>
        <div className="mt-4">
          <SocialLoginButtons />
        </div>
        <p className="mt-4 rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-500">
          데모 계정: demo@studyon.dev / password1234
        </p>
      </Card>
      <p className="mt-6 text-center text-sm text-slate-500">
        아직 계정이 없나요?{' '}
        <Link to="/signup" state={{ from: (location.state as { from?: string } | null)?.from }} className="font-semibold text-brand-600 hover:underline">
          회원가입
        </Link>
      </p>
    </div>
  )
}
