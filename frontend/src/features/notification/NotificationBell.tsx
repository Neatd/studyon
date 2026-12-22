import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useReadNotification } from '@/api/mutations'
import { notificationsQuery, unreadCountQuery } from '@/api/queries'
import type { AppNotification } from '@/api/types'
import { formatDateTime } from '@/lib/format'

const ICONS: Record<AppNotification['type'], string> = {
  STUDY_JOINED: '👋',
  NEW_POST: '📝',
  GOAL_ACHIEVED: '🎯',
  STREAK: '🔥',
  QUIZ_SHARED: '📝',
  BADGE: '🏅',
  CHALLENGE: '🏁',
  WEEKLY_REPORT: '📊',
  SYSTEM_ALERT: '🚨',
  TOGETHER: '⏱',
  SECURITY: '🔐',
}

/** 헤더 알림 종: 안 읽은 개수 배지 + 펼치면 최근 알림 20개 */
export function NotificationBell() {
  const [open, setOpen] = useState(false)
  const ref = useRef<HTMLDivElement>(null)
  const navigate = useNavigate()
  const { data: unread = 0 } = useQuery(unreadCountQuery)
  const list = useQuery({ ...notificationsQuery, enabled: open })
  const read = useReadNotification()

  // 바깥을 누르면 닫기
  useEffect(() => {
    if (!open) return
    const onDown = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('mousedown', onDown)
    return () => document.removeEventListener('mousedown', onDown)
  }, [open])

  const onClick = (n: AppNotification) => {
    if (!n.read) read.mutate(n.id)
    setOpen(false)
    if (n.link) navigate(n.link)
  }

  return (
    <div className="relative" ref={ref}>
      <button
        type="button"
        className="relative rounded-lg p-2 text-slate-600 hover:bg-slate-100"
        aria-label={unread > 0 ? `알림 ${unread}개 안 읽음` : '알림'}
        onClick={() => setOpen((v) => !v)}
      >
        <svg viewBox="0 0 24 24" className="size-5" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
          <path d="M18 8a6 6 0 1 0-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.7 21a2 2 0 0 1-3.4 0" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
        {unread > 0 && (
          <span className="absolute -top-0.5 -right-0.5 min-w-4.5 rounded-full bg-rose-500 px-1 text-center text-[10px] leading-4.5 font-bold text-white">
            {unread > 99 ? '99+' : unread}
          </span>
        )}
      </button>

      {open && (
        <div className="absolute right-0 z-40 mt-2 w-80 overflow-hidden rounded-2xl bg-white shadow-lg ring-1 ring-slate-200">
          <div className="flex items-center justify-between border-b border-slate-100 px-4 py-2.5">
            <p className="text-sm font-semibold">알림</p>
            {unread > 0 && (
              <button type="button" className="text-xs text-brand-600 hover:underline" onClick={() => read.mutate('all')}>
                모두 읽음
              </button>
            )}
          </div>
          <ul className="max-h-96 overflow-y-auto">
            {list.data?.content.length ? (
              list.data.content.map((n) => (
                <li key={n.id}>
                  <button
                    type="button"
                    onClick={() => onClick(n)}
                    className={clsx('flex w-full gap-3 px-4 py-3 text-left hover:bg-slate-50', !n.read && 'bg-brand-50/50')}
                  >
                    <span className="text-lg">{ICONS[n.type]}</span>
                    <span className="min-w-0 flex-1">
                      <span className={clsx('block text-sm', !n.read && 'font-semibold')}>{n.title}</span>
                      {n.body && <span className="block truncate text-xs text-slate-500">{n.body}</span>}
                      <span className="block text-[11px] text-slate-400">{formatDateTime(n.createdAt)}</span>
                    </span>
                    {!n.read && <span className="mt-1.5 size-2 shrink-0 rounded-full bg-brand-500" aria-label="안 읽음" />}
                  </button>
                </li>
              ))
            ) : (
              <li className="px-4 py-10 text-center text-sm text-slate-400">{list.isPending ? '불러오는 중…' : '아직 알림이 없어요'}</li>
            )}
          </ul>
          <Link
            to="/my/profile"
            onClick={() => setOpen(false)}
            className="block border-t border-slate-100 px-4 py-2 text-center text-xs text-slate-500 hover:bg-slate-50 hover:text-brand-700"
          >
            📲 휴대폰·PC 푸시 알림 설정
          </Link>
        </div>
      )}
    </div>
  )
}
