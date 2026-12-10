import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { Link, useLocation, useNavigate } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { getErrorMessage } from '@/api/client'
import { useLogin, useSignup } from '@/api/mutations'
import type { CategoryCode } from '@/api/types'
import { CategoryChips } from '@/components/CategoryChips'
import { EMPTY_CONSENT, requiredConsentGiven } from '@/components/consent'
import { ConsentFields } from '@/components/ConsentFields'
import { Button, Card, Field, Input } from '@/components/ui'

// 서버 검증 규칙(@Valid)과 동일한 규칙을 프론트에서도 먼저 검사한다
const schema = z
  .object({
    email: z.email('이메일 형식이 아닙니다.').max(100),
    password: z.string().min(8, '비밀번호는 8자 이상이어야 합니다.').max(64),
    passwordConfirm: z.string(),
    nickname: z.string().trim().min(2, '닉네임은 2자 이상이어야 합니다.').max(30),
    interests: z.array(z.string()),
  })
  .refine((v) => v.password === v.passwordConfirm, {
    message: '비밀번호가 일치하지 않습니다.',
    path: ['passwordConfirm'],
  })
type FormValues = z.infer<typeof schema>

export default function SignupPage() {
  const navigate = useNavigate()
  const signup = useSignup()
  const login = useLogin()
  const from = (useLocation().state as { from?: string } | null)?.from
  const [consent, setConsent] = useState(EMPTY_CONSENT)
  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { interests: [] },
  })

  const onSubmit = handleSubmit(({ email, password, nickname, interests }) =>
    signup.mutate(
      { email, password, nickname, interests: interests as CategoryCode[], ...consent },
      {
        onSuccess: () =>
          login.mutate(
            { email, password },
            {
              onSuccess: () => {
                toast.success('가입을 환영해요! 🎉')
                navigate(from ?? '/onboarding', { replace: true })
              },
              // 자동 로그인이 실패해도 가입은 끝났으니 로그인 화면으로
              onError: () => navigate('/login', { state: { from } }),
            },
          ),
      },
    ),
  )

  return (
    <div className="mx-auto max-w-md pt-4">
      <h1 className="text-center text-2xl font-bold">회원가입</h1>
      <Card className="mt-6">
        <form onSubmit={onSubmit} className="space-y-4" noValidate>
          <Field label="이메일" error={errors.email?.message}>
            <Input type="email" autoComplete="email" aria-invalid={!!errors.email} {...register('email')} />
          </Field>
          <Field label="비밀번호" error={errors.password?.message} hint="8자 이상">
            <Input type="password" autoComplete="new-password" aria-invalid={!!errors.password} {...register('password')} />
          </Field>
          <Field label="비밀번호 확인" error={errors.passwordConfirm?.message}>
            <Input
              type="password"
              autoComplete="new-password"
              aria-invalid={!!errors.passwordConfirm}
              {...register('passwordConfirm')}
            />
          </Field>
          <Field label="닉네임" error={errors.nickname?.message}>
            <Input aria-invalid={!!errors.nickname} {...register('nickname')} />
          </Field>
          <div className="space-y-1.5">
            <span className="text-sm font-medium text-slate-700">관심 분야 (선택)</span>
            <Controller
              control={control}
              name="interests"
              render={({ field }) => (
                <CategoryChips value={field.value as CategoryCode[]} onChange={field.onChange} />
              )}
            />
          </div>
          <ConsentFields value={consent} onChange={setConsent} />
          {signup.isError && (
            <p className="whitespace-pre-line rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700">
              {getErrorMessage(signup.error)}
            </p>
          )}
          <Button
            type="submit"
            className="w-full"
            size="lg"
            loading={signup.isPending || login.isPending}
            disabled={!requiredConsentGiven(consent)}
          >
            가입하기
          </Button>
        </form>
      </Card>
      <p className="mt-6 text-center text-sm text-slate-500">
        이미 계정이 있나요?{' '}
        <Link to="/login" state={{ from }} className="font-semibold text-brand-600 hover:underline">
          로그인
        </Link>
      </p>
    </div>
  )
}
