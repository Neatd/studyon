import { create } from 'zustand'
import type { Member } from '@/api/types'

/** offline: 연결이 없어 로그인을 확인하지 못했지만, 이 기기에서 마지막으로 로그인한 사람으로 오프라인 기능(집중 모드)만 쓴다 */
type AuthStatus = 'loading' | 'authenticated' | 'offline' | 'guest'

interface AuthState {
  /** Access Token 은 메모리에만 보관한다 (localStorage 에 두면 XSS 로 탈취될 수 있음) */
  accessToken: string | null
  member: Member | null
  status: AuthStatus
  setSession: (accessToken: string, member: Member) => void
  setMember: (member: Member) => void
  setOffline: (member: Member) => void
  clear: () => void
}

/**
 * 오프라인으로 앱을 열 때 누구인지 알기 위한 내 프로필(이 기기에만). 토큰은 두지 않는다 (서버 요청은 연결된 뒤 쿠키로 다시 로그인).
 * 로그아웃·로그인 만료 때 지운다.
 */
const LAST_MEMBER = 'studyon.lastMember.v1'

export function lastMember(): Member | null {
  try {
    const raw = localStorage.getItem(LAST_MEMBER)
    return raw ? (JSON.parse(raw) as Member) : null
  } catch {
    return null
  }
}

function remember(member: Member | null) {
  try {
    if (member) localStorage.setItem(LAST_MEMBER, JSON.stringify(member))
    else localStorage.removeItem(LAST_MEMBER)
  } catch {
    // 저장 공간을 못 쓰면 오프라인으로 열 때만 로그인 화면이 나온다
  }
}

export const useAuthStore = create<AuthState>((set) => ({
  accessToken: null,
  member: null,
  status: 'loading',
  setSession: (accessToken, member) => {
    remember(member)
    set({ accessToken, member, status: 'authenticated' })
  },
  setMember: (member) => {
    remember(member)
    set({ member })
  },
  setOffline: (member) => set({ accessToken: null, member, status: 'offline' }),
  clear: () => {
    remember(null)
    set({ accessToken: null, member: null, status: 'guest' })
  },
}))
