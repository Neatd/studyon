import { create } from 'zustand'
import type { Member } from '@/api/types'

type AuthStatus = 'loading' | 'authenticated' | 'guest'

interface AuthState {
  /** Access Token 은 메모리에만 보관한다 (localStorage 에 두면 XSS 로 탈취될 수 있음) */
  accessToken: string | null
  member: Member | null
  status: AuthStatus
  setSession: (accessToken: string, member: Member) => void
  setMember: (member: Member) => void
  clear: () => void
}

export const useAuthStore = create<AuthState>((set) => ({
  accessToken: null,
  member: null,
  status: 'loading',
  setSession: (accessToken, member) => set({ accessToken, member, status: 'authenticated' }),
  setMember: (member) => set({ member }),
  clear: () => set({ accessToken: null, member: null, status: 'guest' }),
}))
