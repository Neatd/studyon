import { useState } from 'react'
import { getErrorCode, getErrorMessage } from '@/api/client'
import { useTwoFactorLogin } from '@/api/mutations'
import { Button, Card, Field, Input } from '@/components/ui'

interface Props {
  challenge: string
  onDone: () => void
  onRestart: () => void
}

/** 로그인 2단계: 인증 앱의 6자리 코드, 또는 휴대폰을 잃어버렸을 때 복구 코드 */
export function TwoFactorStep({ challenge, onDone, onRestart }: Props) {
  const [useRecovery, setUseRecovery] = useState(false)
  const [code, setCode] = useState('')
  const verify = useTwoFactorLogin()
  const expired = getErrorCode(verify.error) === 'TWO_FACTOR_CHALLENGE_EXPIRED'

  const submit = (e: React.FormEvent) => {
    e.preventDefault()
    const value = code.trim()
    if (!value) return
    verify.mutate({ challenge, code: value }, { onSuccess: onDone })
  }

  return (
    <Card className="mt-6">
      <h2 className="font-bold">2단계 인증</h2>
      <p className="mt-1 text-sm text-slate-500">
        {useRecovery ? '저장해 둔 복구 코드 하나를 입력해주세요. 한 번 쓴 코드는 다시 쓸 수 없어요.' : '인증 앱(Google Authenticator 등)에 보이는 6자리 코드를 입력해주세요.'}
      </p>
      <form onSubmit={submit} className="mt-4 space-y-4" noValidate>
        <Field label={useRecovery ? '복구 코드' : '인증 코드'}>
          {useRecovery ? (
            <Input key="recovery" autoFocus autoComplete="off" placeholder="xxxxx-xxxxx" value={code} onChange={(e) => setCode(e.target.value)} />
          ) : (
            <Input
              key="totp"
              autoFocus
              inputMode="numeric"
              autoComplete="one-time-code"
              maxLength={6}
              placeholder="123456"
              className="tracking-[0.4em]"
              value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
            />
          )}
        </Field>
        {verify.isError && <p className="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700">{getErrorMessage(verify.error)}</p>}
        {expired ? (
          <Button type="button" className="w-full" size="lg" onClick={onRestart}>
            처음부터 다시 로그인
          </Button>
        ) : (
          <Button type="submit" className="w-full" size="lg" loading={verify.isPending} disabled={useRecovery ? code.trim().length < 10 : code.length !== 6}>
            확인
          </Button>
        )}
      </form>
      <div className="mt-4 flex justify-between text-xs text-slate-500">
        <button
          type="button"
          className="hover:underline"
          onClick={() => {
            setUseRecovery((v) => !v)
            setCode('')
            verify.reset()
          }}
        >
          {useRecovery ? '인증 앱 코드로 입력' : '휴대폰을 쓸 수 없나요? 복구 코드로 입력'}
        </button>
        <button type="button" className="hover:underline" onClick={onRestart}>
          다른 계정으로 로그인
        </button>
      </div>
    </Card>
  )
}
