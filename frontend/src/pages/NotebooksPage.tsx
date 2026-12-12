import { useQuery } from '@tanstack/react-query'
import { clsx } from 'clsx'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useCreateNotebook } from '@/api/mutations'
import { cardStatsQuery, notebooksQuery } from '@/api/queries'
import { Button, Card, EmptyState, Input, LinkButton, PageHeader, PageLoader } from '@/components/ui'
import { formatDate } from '@/lib/format'

const EMOJIS = ['📘', '📗', '📙', '📕', '🧪', '💻', '🧮', '🌏', '⚖️', '🩺']

/** AI 노트북 목록 */
export default function NotebooksPage() {
  const { data: notebooks, isPending } = useQuery(notebooksQuery)
  const { data: stats } = useQuery(cardStatsQuery)
  const [title, setTitle] = useState('')
  const [emoji, setEmoji] = useState(EMOJIS[0])
  const create = useCreateNotebook()
  const navigate = useNavigate()

  const onCreate = () => {
    if (!title.trim()) return
    create.mutate(
      { title: title.trim(), emoji },
      {
        onSuccess: (nb) => navigate(`/notebooks/${nb.id}`),
        onError: (e) => toast.error(getErrorMessage(e)),
      },
    )
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="AI 노트북"
        description="강의 자료·요약 노트를 올리면 자료에 근거해 질문에 답하고, 학습 가이드·문제집·암기 카드를 만들어요."
        action={
          stats && stats.dueNow > 0 ? (
            <LinkButton to="/review">🔁 오늘 복습 {stats.dueNow}장</LinkButton>
          ) : undefined
        }
      />

      <Card className="space-y-3">
        <p className="text-sm font-semibold text-slate-700">새 노트북</p>
        <div className="flex flex-wrap gap-1.5">
          {EMOJIS.map((e) => (
            <button
              key={e}
              type="button"
              aria-label={`아이콘 ${e}`}
              onClick={() => setEmoji(e)}
              className={clsx('size-9 rounded-lg text-lg', emoji === e ? 'bg-brand-100 ring-2 ring-brand-500' : 'hover:bg-slate-100')}
            >
              {e}
            </button>
          ))}
        </div>
        <div className="flex gap-2">
          <Input
            placeholder="예: 정보처리기사 필기, 운영체제 중간고사"
            maxLength={100}
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && onCreate()}
            aria-label="노트북 이름"
          />
          <Button onClick={onCreate} loading={create.isPending} disabled={!title.trim()}>
            만들기
          </Button>
        </div>
      </Card>

      {isPending ? (
        <PageLoader />
      ) : !notebooks?.length ? (
        <EmptyState title="아직 노트북이 없어요" description="과목이나 시험마다 노트북을 하나씩 만들어 자료를 모아 보세요." />
      ) : (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {notebooks.map((nb) => (
            <Link key={nb.id} to={`/notebooks/${nb.id}`}>
              <Card className="h-full p-5 transition hover:-translate-y-0.5 hover:shadow-md">
                <p className="text-3xl">{nb.emoji}</p>
                <p className="mt-3 truncate font-bold">{nb.title}</p>
                <p className="mt-1 text-xs text-slate-400">
                  자료 {nb.sourceCount}개 · {formatDate(nb.updatedAt)}
                </p>
              </Card>
            </Link>
          ))}
        </div>
      )}
    </div>
  )
}
