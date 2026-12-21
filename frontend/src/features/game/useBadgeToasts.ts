import { useEffect, useRef } from 'react'
import { toast } from 'sonner'
import type { GameProfile } from '@/api/types'

/** 새 배지는 서버가 처음 확인한 응답에만 실려 오므로, 받은 그 응답에서 한 번 축하한다 */
export function useBadgeToasts(profile: GameProfile | undefined) {
  const shown = useRef(new Set<string>())
  useEffect(() => {
    if (!profile) return
    for (const code of profile.newlyEarned) {
      if (shown.current.has(code)) continue
      shown.current.add(code)
      const badge = profile.badges.find((b) => b.code === code)
      if (badge) toast.success(`${badge.emoji} 새 배지: ${badge.name}`, { description: badge.description })
    }
  }, [profile])
}
