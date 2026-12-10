import { clsx } from 'clsx'
import { Suspense, useState } from 'react'
import { Link, NavLink, Outlet, useNavigate } from 'react-router'
import { useLogout } from '@/api/mutations'
import { useAuthStore } from '@/stores/auth'
import { Button, PageLoader } from './ui'

const NAV = [
  { to: '/', label: '홈', end: true },
  { to: '/studies', label: '스터디 찾기', end: false },
  { to: '/my/studies', label: '내 스터디', end: false },
  { to: '/focus', label: '집중 모드', end: false },
  { to: '/ranking', label: '랭킹', end: false },
]

export function Layout() {
  const member = useAuthStore((s) => s.member)
  const logout = useLogout()
  const navigate = useNavigate()
  const [menuOpen, setMenuOpen] = useState(false)

  const onLogout = () => {
    logout.mutate(undefined, { onSettled: () => navigate('/login') })
  }

  return (
    <div className="min-h-dvh">
      <header className="sticky top-0 z-30 border-b border-slate-200/70 bg-white/80 backdrop-blur">
        <div className="mx-auto flex h-16 max-w-6xl items-center gap-6 px-4">
          <Link to="/" className="flex items-center gap-2 text-lg font-extrabold tracking-tight text-brand-600">
            <img src="/favicon.svg" alt="" className="size-7" />
            StudyOn
          </Link>

          <nav className="hidden gap-1 md:flex">
            {NAV.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  clsx(
                    'rounded-lg px-3 py-2 text-sm font-medium transition-colors',
                    isActive ? 'bg-brand-50 text-brand-700' : 'text-slate-600 hover:bg-slate-100',
                  )
                }
              >
                {item.label}
              </NavLink>
            ))}
          </nav>

          <div className="ml-auto flex items-center gap-2">
            {member ? (
              <>
                <Link to="/my/profile" className="hidden text-sm font-medium text-slate-600 hover:text-slate-900 sm:block">
                  {member.nickname}님
                </Link>
                <Button variant="ghost" size="sm" onClick={onLogout}>
                  로그아웃
                </Button>
              </>
            ) : (
              <Button size="sm" onClick={() => navigate('/login')}>
                로그인
              </Button>
            )}
            <button
              className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 md:hidden"
              aria-label="메뉴 열기"
              onClick={() => setMenuOpen((v) => !v)}
            >
              ☰
            </button>
          </div>
        </div>

        {menuOpen && (
          <nav className="border-t border-slate-100 bg-white px-4 py-2 md:hidden">
            {NAV.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={() => setMenuOpen(false)}
                className={({ isActive }) =>
                  clsx('block rounded-lg px-3 py-2 text-sm', isActive ? 'bg-brand-50 text-brand-700' : 'text-slate-600')
                }
              >
                {item.label}
              </NavLink>
            ))}
          </nav>
        )}
      </header>

      <main className="mx-auto max-w-6xl px-4 py-8">
        <Suspense fallback={<PageLoader />}>
          <Outlet />
        </Suspense>
      </main>
    </div>
  )
}
