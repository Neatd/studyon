import { useQuery } from '@tanstack/react-query'
import QRCode from 'qrcode'
import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import {
  useDisableTwoFactor,
  useEnableTwoFactor,
  useRegenerateRecoveryCodes,
  useRevokeOtherSessions,
  useRevokeSession,
  useTwoFactorSetup,
} from '@/api/mutations'
import { sessionsQuery, twoFactorQuery } from '@/api/queries'
import type { SessionView, TwoFactorSetup } from '@/api/types'
import { Button, Card, Field, Input } from '@/components/ui'
import { formatDateTime } from '@/lib/format'

/** 내 정보 > 보안: 2단계 인증과 로그인한 기기 */
export function SecuritySection() {
  useEffect(() => {
    // 알림의 "/my/profile#security" 링크로 들어오면 이 위치로
    if (window.location.hash === '#security') document.getElementById('security')?.scrollIntoView({ block: 'start' })
  }, [])
  return (
    <section id="security" className="scroll-mt-20 space-y-6" aria-label="보안">
      <TwoFactorCard />
      <SessionsCard />
    </section>
  )
}

// ── 2단계 인증 ─────────────────────────────────────────

function TwoFactorCard() {
  const { data: status } = useQuery(twoFactorQuery)
  const [setup, setSetup] = useState<TwoFactorSetup | null>(null)
  const [codes, setCodes] = useState<string[] | null>(null)
  const startSetup = useTwoFactorSetup()

  if (!status) return null

  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="font-bold">2단계 인증</h2>
          <p className="mt-0.5 text-sm text-slate-500">
            {status.enabled
              ? `켜져 있어요. 로그인할 때 인증 앱 코드도 확인해요. 남은 복구 코드 ${status.recoveryCodesLeft}개`
              : '비밀번호가 새어도 휴대폰의 인증 앱 코드 없이는 로그인할 수 없게 해요.'}
          </p>
        </div>
        {status.enabled ? (
          <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-700">사용 중</span>
        ) : (
          !setup &&
          !codes && (
            <Button
              size="sm"
              loading={startSetup.isPending}
              onClick={() => startSetup.mutate(undefined, { onSuccess: setSetup, onError: (e) => toast.error(getErrorMessage(e)) })}
            >
              켜기
            </Button>
          )
        )}
      </div>

      {codes ? (
        <RecoveryCodesBox codes={codes} onClose={() => setCodes(null)} />
      ) : setup ? (
        <SetupSteps
          setup={setup}
          onCancel={() => setSetup(null)}
          onEnabled={(c) => {
            setSetup(null)
            setCodes(c)
          }}
        />
      ) : (
        status.enabled && <ManageTwoFactor recoveryLeft={status.recoveryCodesLeft} onNewCodes={setCodes} />
      )}
    </Card>
  )
}

function SetupSteps({ setup, onCancel, onEnabled }: { setup: TwoFactorSetup; onCancel: () => void; onEnabled: (codes: string[]) => void }) {
  const [qr, setQr] = useState<string | null>(null)
  const [code, setCode] = useState('')
  const enable = useEnableTwoFactor()

  useEffect(() => {
    let alive = true
    QRCode.toDataURL(setup.otpauthUri, { margin: 1, width: 176 })
      .then((url) => alive && setQr(url))
      .catch(() => alive && setQr(null))
    return () => {
      alive = false
    }
  }, [setup.otpauthUri])

  const submit = (e: React.FormEvent) => {
    e.preventDefault()
    enable.mutate(code, {
      onSuccess: (r) => {
        toast.success('2단계 인증을 켰어요.')
        onEnabled(r.codes)
      },
    })
  }

  return (
    <div className="mt-4 space-y-4 border-t border-slate-100 pt-4">
      <ol className="list-decimal space-y-1 pl-5 text-sm text-slate-600">
        <li>휴대폰에서 Google Authenticator, Microsoft Authenticator 같은 인증 앱을 여세요.</li>
        <li>아래 QR 코드를 찍거나, 키를 직접 입력하세요.</li>
        <li>앱에 보이는 6자리 코드를 입력하면 켜져요.</li>
      </ol>
      <div className="flex flex-wrap items-center gap-4">
        {qr ? (
          <img src={qr} alt="인증 앱에 등록할 QR 코드" width={176} height={176} className="rounded-lg ring-1 ring-slate-200" />
        ) : (
          <div className="size-44 animate-pulse rounded-lg bg-slate-100" />
        )}
        <div className="min-w-0 text-sm">
          <p className="text-slate-500">직접 입력할 키</p>
          <code data-testid="totp-secret" className="mt-1 block break-all rounded bg-slate-50 px-2 py-1 font-mono text-xs select-all">
            {setup.secret.replace(/(.{4})/g, '$1 ').trim()}
          </code>
        </div>
      </div>
      <form onSubmit={submit} className="flex flex-wrap items-end gap-2" noValidate>
        <Field label="인증 코드" error={enable.isError ? getErrorMessage(enable.error) : undefined}>
          <Input
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            placeholder="123456"
            className="w-36 tracking-[0.3em]"
            value={code}
            onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
          />
        </Field>
        <Button type="submit" loading={enable.isPending} disabled={code.length !== 6}>
          확인하고 켜기
        </Button>
        <Button type="button" variant="ghost" onClick={onCancel}>
          취소
        </Button>
      </form>
    </div>
  )
}

function RecoveryCodesBox({ codes, onClose }: { codes: string[]; onClose: () => void }) {
  const text = codes.join('\n')
  const copy = () =>
    navigator.clipboard
      .writeText(text)
      .then(() => toast.success('복구 코드를 복사했어요.'))
      .catch(() => toast.error('복사하지 못했어요. 직접 적어두세요.'))
  const download = () => {
    const url = URL.createObjectURL(new Blob([`StudyOn 복구 코드 (각 코드는 한 번만 쓸 수 있어요)\n\n${text}\n`], { type: 'text/plain' }))
    const a = document.createElement('a')
    a.href = url
    a.download = 'studyon-recovery-codes.txt'
    a.click()
    URL.revokeObjectURL(url)
  }
  return (
    <div className="mt-4 space-y-3 rounded-xl bg-amber-50 p-4 ring-1 ring-amber-200">
      <p className="text-sm font-semibold text-amber-900">복구 코드를 안전한 곳에 저장하세요</p>
      <p className="text-xs text-amber-800">휴대폰을 잃어버렸을 때 이 코드로 로그인할 수 있어요. 각 코드는 한 번만 쓸 수 있고, 이 화면을 닫으면 다시 볼 수 없어요.</p>
      <ul data-testid="recovery-codes" className="grid grid-cols-2 gap-1 font-mono text-sm">
        {codes.map((c) => (
          <li key={c}>{c}</li>
        ))}
      </ul>
      <div className="flex flex-wrap gap-2">
        <Button size="sm" variant="secondary" onClick={copy}>
          복사
        </Button>
        <Button size="sm" variant="secondary" onClick={download}>
          파일로 저장
        </Button>
        <Button size="sm" onClick={onClose}>
          저장했어요
        </Button>
      </div>
    </div>
  )
}

/** 끄기·복구 코드 새로 받기: 둘 다 지금 코드(또는 복구 코드)로 한 번 더 확인 */
function ManageTwoFactor({ recoveryLeft, onNewCodes }: { recoveryLeft: number; onNewCodes: (codes: string[]) => void }) {
  const [action, setAction] = useState<'disable' | 'regenerate' | null>(null)
  const [code, setCode] = useState('')
  const disable = useDisableTwoFactor()
  const regenerate = useRegenerateRecoveryCodes()
  const pending = disable.isPending || regenerate.isPending
  const error = disable.error ?? regenerate.error

  const close = () => {
    setAction(null)
    setCode('')
    disable.reset()
    regenerate.reset()
  }
  const submit = (e: React.FormEvent) => {
    e.preventDefault()
    const value = code.trim()
    if (action === 'disable') {
      disable.mutate(value, {
        onSuccess: () => {
          toast.success('2단계 인증을 껐어요.')
          close()
        },
      })
    } else if (action === 'regenerate') {
      regenerate.mutate(value, {
        onSuccess: (r) => {
          close()
          onNewCodes(r.codes)
        },
      })
    }
  }

  if (!action) {
    return (
      <div className="mt-4 flex flex-wrap gap-2">
        <Button size="sm" variant={recoveryLeft <= 2 ? 'primary' : 'secondary'} onClick={() => setAction('regenerate')}>
          복구 코드 새로 받기
        </Button>
        <Button size="sm" variant="ghost" onClick={() => setAction('disable')}>
          끄기
        </Button>
      </div>
    )
  }
  return (
    <form onSubmit={submit} className="mt-4 flex flex-wrap items-end gap-2 border-t border-slate-100 pt-4" noValidate>
      <Field label={action === 'disable' ? '끄려면 인증 코드 또는 복구 코드' : '인증 코드 (예전 복구 코드는 모두 무효가 돼요)'} error={error ? getErrorMessage(error) : undefined}>
        <Input autoFocus autoComplete="one-time-code" className="w-48" value={code} onChange={(e) => setCode(e.target.value)} />
      </Field>
      <Button type="submit" variant={action === 'disable' ? 'danger' : 'primary'} loading={pending} disabled={!code.trim()}>
        {action === 'disable' ? '2단계 인증 끄기' : '새로 받기'}
      </Button>
      <Button type="button" variant="ghost" onClick={close}>
        취소
      </Button>
    </form>
  )
}

// ── 로그인한 기기 ──────────────────────────────────────

function SessionsCard() {
  const { data: sessions } = useQuery(sessionsQuery)
  const revoke = useRevokeSession()
  const revokeOthers = useRevokeOtherSessions()
  if (!sessions) return null
  const others = sessions.filter((s) => !s.current).length

  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="font-bold">로그인한 기기</h2>
          <p className="mt-0.5 text-sm text-slate-500">모르는 기기가 있으면 로그아웃시키고 비밀번호를 바꿔주세요.</p>
        </div>
        {others > 0 && (
          <Button
            size="sm"
            variant="secondary"
            loading={revokeOthers.isPending}
            onClick={() => {
              if (!window.confirm(`이 기기를 빼고 ${others}개 기기에서 로그아웃할까요?`)) return
              revokeOthers.mutate(undefined, {
                onSuccess: (r) => toast.success(`${r.revoked}개 기기에서 로그아웃했어요.`),
                onError: (e) => toast.error(getErrorMessage(e)),
              })
            }}
          >
            다른 기기 모두 로그아웃
          </Button>
        )}
      </div>
      <ul className="mt-4 divide-y divide-slate-100" aria-label="로그인한 기기 목록">
        {sessions.map((s) => (
          <SessionRow
            key={s.id}
            session={s}
            pending={revoke.isPending && revoke.variables === s.id}
            onRevoke={() =>
              revoke.mutate(s.id, {
                onSuccess: () => toast.success(`${s.device}에서 로그아웃했어요.`),
                onError: (e) => toast.error(getErrorMessage(e)),
              })
            }
          />
        ))}
      </ul>
    </Card>
  )
}

function SessionRow({ session, pending, onRevoke }: { session: SessionView; pending: boolean; onRevoke: () => void }) {
  const mobile = /iPhone|iPad|Android/.test(session.device)
  return (
    <li className="flex items-center justify-between gap-3 py-3">
      <div className="flex min-w-0 items-center gap-3">
        <span aria-hidden className="text-xl">
          {mobile ? '📱' : '💻'}
        </span>
        <div className="min-w-0">
          <p className="truncate text-sm font-semibold">
            {session.device}
            {session.current && <span className="ml-2 rounded-full bg-brand-50 px-2 py-0.5 text-xs font-semibold text-brand-700">이 기기</span>}
          </p>
          <p className="text-xs text-slate-500">
            {session.ip} · 마지막 사용 {formatDateTime(session.lastUsedAt)} · 로그인 {formatDateTime(session.startedAt)}
          </p>
        </div>
      </div>
      {!session.current && (
        <Button size="sm" variant="ghost" loading={pending} onClick={onRevoke} aria-label={`${session.device} 로그아웃`}>
          로그아웃
        </Button>
      )}
    </li>
  )
}
