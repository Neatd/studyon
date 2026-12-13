import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { toast } from 'sonner'
import { api, getErrorMessage } from '@/api/client'
import { Button, Card } from '@/components/ui'
import { currentSubscription, disablePush, enablePush, pushSupport } from '@/lib/push'

interface PushConfig {
  publicKey: string
  devices: number
}

/** 내 정보: 휴대폰·PC 푸시 알림 켜고 끄기 */
export function PushSettings() {
  const queryClient = useQueryClient()
  const support = pushSupport()
  const config = useQuery({
    queryKey: ['push', 'config'],
    queryFn: async () => (await api.get<PushConfig>('/push/config')).data,
    enabled: support === 'supported',
  })
  const [enabled, setEnabled] = useState<boolean | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    if (support !== 'supported') return
    let alive = true
    currentSubscription().then((s) => alive && setEnabled(s !== null))
    return () => {
      alive = false
    }
  }, [support])

  const toggle = async () => {
    if (!config.data) return
    setBusy(true)
    try {
      if (enabled) {
        await disablePush()
        setEnabled(false)
        toast.success('이 기기의 푸시 알림을 껐어요.')
      } else {
        await enablePush(config.data.publicKey)
        setEnabled(true)
        toast.success('푸시 알림을 켰어요. 테스트 알림을 보내 확인해 보세요.')
      }
      await queryClient.invalidateQueries({ queryKey: ['push', 'config'] })
    } catch (e) {
      toast.error(e instanceof Error && !('response' in e) ? e.message : getErrorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  const test = async () => {
    try {
      const { data } = await api.post<{ delivered: number }>('/push/test')
      if (data.delivered > 0) toast.success(`기기 ${data.delivered}대로 보냈어요. 잠시 후 알림이 떠요.`)
      else toast.error('보내지 못했어요. 알림을 껐다 다시 켜 보세요.')
    } catch (e) {
      toast.error(getErrorMessage(e))
    }
  }

  return (
    <Card aria-label="푸시 알림 설정">
      <h2 className="font-bold">📲 푸시 알림</h2>
      <p className="mt-1 text-sm text-slate-500">
        앱을 닫아도 휴대폰·PC 로 알려드려요: 스터디 소식, 공유된 문제집, 목표 달성, 그리고 저녁 9시에 연속 기록이 끊기기 전 한 번.
      </p>
      {support === 'ios-needs-install' && (
        <p className="mt-3 rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">
          아이폰·아이패드는 사파리에서 <b>공유 → 홈 화면에 추가</b>로 앱을 설치한 뒤, 설치한 앱에서 켤 수 있어요 (iOS 16.4 이상).
        </p>
      )}
      {support === 'unsupported' && <p className="mt-3 text-sm text-slate-400">이 브라우저는 웹 푸시를 지원하지 않아요.</p>}
      {support === 'supported' && (
        <div className="mt-4 flex flex-wrap items-center gap-2">
          <Button onClick={toggle} loading={busy} disabled={enabled === null || !config.data} variant={enabled ? 'secondary' : 'primary'}>
            {enabled ? '이 기기에서 끄기' : '이 기기에서 켜기'}
          </Button>
          {enabled && (
            <Button variant="ghost" onClick={test}>
              테스트 알림 보내기
            </Button>
          )}
          {config.data && config.data.devices > 0 && <span className="text-xs text-slate-400">알림 받는 기기 {config.data.devices}대</span>}
        </div>
      )}
    </Card>
  )
}
