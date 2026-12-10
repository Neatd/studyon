import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { categoriesQuery } from '@/api/queries'
import type { CategoryCode } from '@/api/types'

/** 관심사 다중 선택 (카테고리 목록과 한글 라벨은 서버에서 받아온다) */
export function CategoryChips({ value, onChange }: { value: CategoryCode[]; onChange: (next: CategoryCode[]) => void }) {
  const { data: categories = [] } = useQuery(categoriesQuery)

  const toggle = (code: CategoryCode) =>
    onChange(value.includes(code) ? value.filter((c) => c !== code) : [...value, code])

  return (
    <div className="flex flex-wrap gap-2">
      {categories.map((c) => {
        const selected = value.includes(c.code)
        return (
          <button
            key={c.code}
            type="button"
            onClick={() => toggle(c.code)}
            aria-pressed={selected}
            className={clsx(
              'rounded-full px-3 py-1.5 text-sm font-medium ring-1 transition',
              selected ? 'bg-brand-600 text-white ring-brand-600' : 'bg-white text-slate-600 ring-slate-200 hover:ring-brand-300',
            )}
          >
            {c.label}
          </button>
        )
      })}
    </div>
  )
}
