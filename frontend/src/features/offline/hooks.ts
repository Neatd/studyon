import { useSyncExternalStore } from 'react'
import { onOutboxChange, pendingFor } from '@/lib/outbox'

function subscribeOnline(listener: () => void) {
  window.addEventListener('online', listener)
  window.addEventListener('offline', listener)
  return () => {
    window.removeEventListener('online', listener)
    window.removeEventListener('offline', listener)
  }
}

export function useOnline() {
  return useSyncExternalStore(subscribeOnline, () => navigator.onLine, () => true)
}

/** 이 기기에 보관 중인 내 집중 기록 수 */
export function usePendingLogs(memberId: number | undefined) {
  return useSyncExternalStore(onOutboxChange, () => pendingFor(memberId).length, () => 0)
}
