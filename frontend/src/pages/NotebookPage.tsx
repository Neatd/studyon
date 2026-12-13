import { useQuery } from '@tanstack/react-query'
import { useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useDeleteNotebook } from '@/api/mutations'
import { notebookQuery } from '@/api/queries'
import { Button, EmptyState, LinkButton, PageLoader } from '@/components/ui'
import { ChatPanel } from '@/features/notebook/ChatPanel'
import { SourcesPanel } from '@/features/notebook/SourcesPanel'
import { StudioPanel } from '@/features/notebook/StudioPanel'
import { useAskStream } from '@/features/notebook/useAskStream'

/** AI 노트북: 자료(왼쪽) · 질문(가운데) · 스튜디오(오른쪽) */
export default function NotebookPage() {
  const id = Number(useParams().id)
  const { data: notebook, isPending, isError } = useQuery(notebookQuery(id))
  const remove = useDeleteNotebook()
  const navigate = useNavigate()
  // 질문은 채팅창과 스튜디오(학습 가이드의 "생각해 볼 질문")가 함께 쓴다
  const ask = useAskStream(id)

  if (isPending) return <PageLoader />
  if (isError || !notebook) {
    return <EmptyState title="노트북을 찾을 수 없어요" action={<LinkButton to="/notebooks">노트북 목록</LinkButton>} />
  }

  const onDelete = () => {
    if (!window.confirm(`'${notebook.title}' 노트북을 지울까요? 자료·채팅·문제집·카드가 모두 지워져요.`)) return
    remove.mutate(notebook.id, {
      onSuccess: () => navigate('/notebooks', { replace: true }),
      onError: (e) => toast.error(getErrorMessage(e)),
    })
  }

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-3">
        <h1 className="flex items-center gap-2 text-2xl font-bold">
          <span>{notebook.emoji}</span>
          <span className="truncate">{notebook.title}</span>
        </h1>
        <Button variant="ghost" size="sm" onClick={onDelete}>
          노트북 삭제
        </Button>
      </div>
      <div className="grid gap-4 lg:grid-cols-[260px_1fr_340px]">
        <SourcesPanel notebook={notebook} />
        <ChatPanel notebook={notebook} ask={ask} />
        <StudioPanel
          notebook={notebook}
          onAsk={(q) => {
            if (!ask.isPending) void ask.ask(q)
          }}
        />
      </div>
    </div>
  )
}
