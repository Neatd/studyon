import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { type FormEvent, useState } from 'react'
import { useSearchParams } from 'react-router'
import { categoriesQuery, studySearchQuery } from '@/api/queries'
import type { CategoryCode } from '@/api/types'
import { Pagination } from '@/components/Pagination'
import { StudyCard } from '@/components/StudyCard'
import { Button, EmptyState, Input, LinkButton, PageHeader, PageLoader } from '@/components/ui'
import { useAuthStore } from '@/stores/auth'

/**
 * 검색 조건을 URL 쿼리스트링(?category=&keyword=&page=)에 저장한다.
 * 새로고침/뒤로가기/링크 공유 시에도 같은 결과가 보인다.
 */
export default function StudiesPage() {
  const [params, setParams] = useSearchParams()
  const category = (params.get('category') as CategoryCode | null) ?? undefined
  const keyword = params.get('keyword') ?? undefined
  const page = Number(params.get('page') ?? 0)

  const [input, setInput] = useState(keyword ?? '')
  const isLoggedIn = useAuthStore((s) => s.status === 'authenticated')
  const { data: categories = [] } = useQuery(categoriesQuery)
  const { data, isPending, isFetching } = useQuery(studySearchQuery({ category, keyword, page }))

  const update = (next: Record<string, string | undefined>) => {
    const merged = new URLSearchParams(params)
    Object.entries(next).forEach(([k, v]) => (v ? merged.set(k, v) : merged.delete(k)))
    if (!('page' in next)) merged.delete('page')
    setParams(merged)
  }

  const onSearch = (e: FormEvent) => {
    e.preventDefault()
    update({ keyword: input.trim() || undefined })
  }

  return (
    <div>
      <PageHeader
        title="스터디 찾기"
        description="함께 공부할 스터디를 찾아보세요."
        action={
          isLoggedIn && <LinkButton to="/studies/new">+ 스터디 만들기</LinkButton>
        }
      />

      <form onSubmit={onSearch} className="flex gap-2">
        <Input placeholder="스터디 이름으로 검색" value={input} onChange={(e) => setInput(e.target.value)} />
        <Button type="submit" variant="secondary" className="shrink-0">
          검색
        </Button>
      </form>

      <div className="mt-4 flex flex-wrap gap-2">
        <CategoryButton active={!category} onClick={() => update({ category: undefined })}>
          전체
        </CategoryButton>
        {categories.map((c) => (
          <CategoryButton key={c.code} active={category === c.code} onClick={() => update({ category: c.code })}>
            {c.label}
          </CategoryButton>
        ))}
      </div>

      <div className={clsx('mt-6 transition-opacity', isFetching && 'opacity-60')}>
        {isPending ? (
          <PageLoader />
        ) : data?.content.length ? (
          <>
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {data.content.map((s) => (
                <StudyCard key={s.id} study={s} />
              ))}
            </div>
            <Pagination page={page} totalPages={data.totalPages} onChange={(p) => update({ page: String(p) })} />
          </>
        ) : (
          <EmptyState title="조건에 맞는 스터디가 없어요" description="다른 키워드나 카테고리로 찾아보세요." />
        )}
      </div>
    </div>
  )
}

function CategoryButton({ active, onClick, children }: { active: boolean; onClick: () => void; children: string }) {
  return (
    <button
      onClick={onClick}
      className={clsx(
        'rounded-full px-3.5 py-1.5 text-sm font-medium transition',
        active ? 'bg-slate-900 text-white' : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:ring-slate-300',
      )}
    >
      {children}
    </button>
  )
}
