import { api } from '@/api/client'

/** VAPID 공개키(base64url) → PushManager.subscribe 가 받는 바이트 */
export function urlBase64ToUint8Array(base64: string): Uint8Array<ArrayBuffer> {
  const padded = (base64 + '='.repeat((4 - (base64.length % 4)) % 4)).replace(/-/g, '+').replace(/_/g, '/')
  const raw = atob(padded)
  const out = new Uint8Array(new ArrayBuffer(raw.length))
  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i)
  return out
}

export type PushSupport =
  | 'supported'
  /** iPhone·iPad: 홈 화면에 추가한 앱에서만 웹 푸시가 된다 (iOS 16.4+) */
  | 'ios-needs-install'
  | 'unsupported'

export function pushSupport(): PushSupport {
  if (typeof window === 'undefined') return 'unsupported'
  const ios = /iPad|iPhone|iPod/.test(navigator.userAgent)
  const standalone = window.matchMedia?.('(display-mode: standalone)').matches || (navigator as { standalone?: boolean }).standalone
  if (ios && !standalone) return 'ios-needs-install'
  return 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window ? 'supported' : 'unsupported'
}

async function registration() {
  // 개발 서버에서는 서비스 워커를 등록하지 않으므로 여기서 등록 (운영에서는 이미 등록돼 있음)
  return (await navigator.serviceWorker.getRegistration()) ?? navigator.serviceWorker.register('/sw.js')
}

export async function currentSubscription() {
  if (pushSupport() !== 'supported') return null
  const reg = await navigator.serviceWorker.getRegistration()
  return (await reg?.pushManager.getSubscription()) ?? null
}

/** 알림 권한을 묻고, 이 브라우저를 구독해 서버에 등록 */
export async function enablePush(publicKey: string) {
  const permission = await Notification.requestPermission()
  if (permission !== 'granted') {
    throw new Error(permission === 'denied' ? '브라우저 설정에서 이 사이트의 알림이 차단돼 있어요. 주소창 왼쪽 자물쇠 → 알림 → 허용으로 바꿔 주세요.' : '알림 허용을 눌러야 받을 수 있어요.')
  }
  const reg = await registration()
  await navigator.serviceWorker.ready
  const existing = await reg.pushManager.getSubscription()
  const subscription =
    existing ?? (await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: urlBase64ToUint8Array(publicKey) }))
  const json = subscription.toJSON()
  await api.post('/push/subscriptions', { endpoint: subscription.endpoint, p256dh: json.keys?.p256dh, auth: json.keys?.auth })
}

export async function disablePush() {
  const subscription = await currentSubscription()
  if (!subscription) return
  await api.post('/push/subscriptions/remove', { endpoint: subscription.endpoint }).catch(() => undefined)
  await subscription.unsubscribe()
}
