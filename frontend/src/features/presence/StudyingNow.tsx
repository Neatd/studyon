import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { presenceQuery } from '@/api/queries'

/** "지금 N명 공부 중" 배지 (0명이면 숨김 — 빈 방처럼 보이지 않게) */
export function StudyingNow({ className }: { className?: string }) {
  const { data = 0 } = useQuery(presenceQuery)
  if (data <= 0) return null
  return (
    <span className={clsx('inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700', className)}>
      <span className="relative flex size-2">
        <span className="absolute inline-flex size-full animate-ping rounded-full bg-emerald-400 opacity-75" />
        <span className="relative inline-flex size-2 rounded-full bg-emerald-500" />
      </span>
      지금 {data}명 공부 중
    </span>
  )
}
