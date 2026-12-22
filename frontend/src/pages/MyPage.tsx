import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import { useEffect } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { getErrorMessage } from '@/api/client'
import { useChangePassword, useUpdateProfile, useWithdraw } from '@/api/mutations'
import { meQuery } from '@/api/queries'
import type { CategoryCode } from '@/api/types'
import { CategoryChips } from '@/components/CategoryChips'
import { Button, Card, Field, Input, PageHeader, PageLoader } from '@/components/ui'
import { PushSettings } from '@/features/notification/PushSettings'
import { SecuritySection } from '@/features/security/SecuritySection'

const profileSchema = z.object({
  nickname: z.string().trim().min(2, '닉네임은 2자 이상이어야 합니다.').max(30),
  interests: z.array(z.string()),
})

const passwordSchema = z
  .object({
    currentPassword: z.string().min(1, '현재 비밀번호를 입력해주세요.'),
    newPassword: z.string().min(8, '8자 이상 입력해주세요.').max(64),
    confirm: z.string(),
  })
  .refine((v) => v.newPassword === v.confirm, { message: '비밀번호가 일치하지 않습니다.', path: ['confirm'] })

export default function MyPage() {
  const { data: me, isPending } = useQuery(meQuery)
  if (isPending || !me) return <PageLoader />

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <PageHeader title="내 정보" description={me.email.endsWith('@social.studyon') ? undefined : me.email} />
      <ProfileForm nickname={me.nickname} interests={me.interests} />
      {me.provider === 'LOCAL' ? (
        <PasswordForm />
      ) : (
        <Card>
          <h2 className="font-bold">로그인 방식</h2>
          <p className="mt-1 text-sm text-slate-500">
            {me.provider === 'GOOGLE' ? 'Google' : '카카오'} 계정으로 로그인하고 있어요. 비밀번호는 해당 서비스에서 관리돼요.
          </p>
        </Card>
      )}
      <SecuritySection />
      <PushSettings />
      <WithdrawSection />
    </div>
  )
}

function ProfileForm({ nickname, interests }: { nickname: string; interests: CategoryCode[] }) {
  const update = useUpdateProfile()
  const {
    register,
    control,
    handleSubmit,
    reset,
    formState: { errors, isDirty },
  } = useForm<z.infer<typeof profileSchema>>({
    resolver: zodResolver(profileSchema),
    defaultValues: { nickname, interests },
  })

  useEffect(() => reset({ nickname, interests }), [nickname, interests, reset])

  const onSubmit = handleSubmit((values) =>
    update.mutate(
      { nickname: values.nickname, interests: values.interests as CategoryCode[] },
      {
        onSuccess: () => toast.success('프로필을 저장했어요.'),
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    ),
  )

  return (
    <Card>
      <h2 className="mb-4 font-bold">프로필</h2>
      <form onSubmit={onSubmit} className="space-y-4" noValidate>
        <Field label="닉네임" error={errors.nickname?.message}>
          <Input aria-invalid={!!errors.nickname} {...register('nickname')} />
        </Field>
        <div className="space-y-1.5">
          <span className="text-sm font-medium text-slate-700">관심 분야</span>
          <Controller
            control={control}
            name="interests"
            render={({ field }) => <CategoryChips value={field.value as CategoryCode[]} onChange={field.onChange} />}
          />
        </div>
        <div className="flex justify-end">
          <Button type="submit" disabled={!isDirty} loading={update.isPending}>
            저장
          </Button>
        </div>
      </form>
    </Card>
  )
}

function PasswordForm() {
  const change = useChangePassword()
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<z.infer<typeof passwordSchema>>({ resolver: zodResolver(passwordSchema) })

  const onSubmit = handleSubmit(({ currentPassword, newPassword }) =>
    change.mutate(
      { currentPassword, newPassword },
      {
        onSuccess: () => {
          toast.success('비밀번호를 변경했어요. 다른 기기에서는 로그아웃됩니다.')
          reset()
        },
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    ),
  )

  return (
    <Card>
      <h2 className="mb-4 font-bold">비밀번호 변경</h2>
      <form onSubmit={onSubmit} className="space-y-4" noValidate>
        <Field label="현재 비밀번호" error={errors.currentPassword?.message}>
          <Input type="password" autoComplete="current-password" {...register('currentPassword')} />
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="새 비밀번호" error={errors.newPassword?.message}>
            <Input type="password" autoComplete="new-password" {...register('newPassword')} />
          </Field>
          <Field label="새 비밀번호 확인" error={errors.confirm?.message}>
            <Input type="password" autoComplete="new-password" {...register('confirm')} />
          </Field>
        </div>
        <div className="flex justify-end">
          <Button type="submit" variant="secondary" loading={change.isPending}>
            변경
          </Button>
        </div>
      </form>
    </Card>
  )
}

function WithdrawSection() {
  const withdraw = useWithdraw()
  const navigate = useNavigate()

  const onWithdraw = () => {
    if (!window.confirm('탈퇴하면 학습 기록과 작성한 글이 모두 삭제됩니다. 정말 탈퇴할까요?')) return
    withdraw.mutate(undefined, {
      onSuccess: () => {
        toast.success('탈퇴가 완료되었습니다.')
        navigate('/', { replace: true })
      },
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }

  return (
    <Card className="flex flex-wrap items-center justify-between gap-3 ring-rose-100">
      <div>
        <h2 className="font-bold text-rose-700">회원 탈퇴</h2>
        <p className="mt-0.5 text-sm text-slate-500">다른 멤버가 있는 스터디의 스터디장은 먼저 스터디를 정리해야 해요.</p>
      </div>
      <Button variant="danger" onClick={onWithdraw} loading={withdraw.isPending}>
        탈퇴하기
      </Button>
    </Card>
  )
}
