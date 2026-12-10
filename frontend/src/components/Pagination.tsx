import { clsx } from 'clsx'
import type { ReactNode } from 'react'

/** page 는 0부터 시작 (Spring Data 와 동일) */
export function Pagination({
  page,
  totalPages,
  onChange,
}: {
  page: number
  totalPages: number
  onChange: (page: number) => void
}) {
  if (totalPages <= 1) return null

  const start = Math.max(0, Math.min(page - 2, totalPages - 5))
  const pages = Array.from({ length: Math.min(5, totalPages) }, (_, i) => start + i)

  return (
    <nav className="mt-8 flex justify-center gap-1" aria-label="페이지">
      <PageButton disabled={page === 0} onClick={() => onChange(page - 1)}>
        이전
      </PageButton>
      {pages.map((p) => (
        <PageButton key={p} active={p === page} onClick={() => onChange(p)}>
          {p + 1}
        </PageButton>
      ))}
      <PageButton disabled={page >= totalPages - 1} onClick={() => onChange(page + 1)}>
        다음
      </PageButton>
    </nav>
  )
}

function PageButton({
  active,
  disabled,
  onClick,
  children,
}: {
  active?: boolean
  disabled?: boolean
  onClick: () => void
  children: ReactNode
}) {
  return (
    <button
      disabled={disabled}
      onClick={onClick}
      aria-current={active ? 'page' : undefined}
      className={clsx(
        'min-w-9 rounded-lg px-3 py-1.5 text-sm font-medium transition-colors disabled:opacity-40',
        active ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-100',
      )}
    >
      {children}
    </button>
  )
}
