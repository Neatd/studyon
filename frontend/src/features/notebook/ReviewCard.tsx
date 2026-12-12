import { useQuery } from '@tanstack/react-query'
import { cardStatsQuery, notebooksQuery } from '@/api/queries'
import { Card, LinkButton } from '@/components/ui'

/** 대시보드: 오늘 복습할 카드 + AI 노트북 바로가기 */
export function ReviewCard() {
  const { data: stats } = useQuery(cardStatsQuery)
  const { data: notebooks = [] } = useQuery(notebooksQuery)
  const due = stats?.dueNow ?? 0

  return (
    <Card className="flex flex-wrap items-center gap-4">
      <div className="text-3xl">{due > 0 ? '🔁' : '📚'}</div>
      <div className="min-w-0 flex-1">
        <p className="font-bold">{due > 0 ? `오늘 복습할 카드 ${due}장` : 'AI 노트북으로 공부 자료 정리하기'}</p>
        <p className="text-sm text-slate-500">
          {due > 0
            ? `잊어버릴 즈음 다시 보는 게 가장 오래 기억돼요. 오늘 ${stats?.reviewedToday ?? 0}장 복습했어요.`
            : notebooks.length > 0
              ? `노트북 ${notebooks.length}개 · 자료로 문제집을 만들어 풀어보세요.`
              : 'PDF 를 올리면 질문에 답하고, 요약·문제집·암기 카드를 만들어요.'}
        </p>
      </div>
      {due > 0 ? <LinkButton to="/review">복습 시작</LinkButton> : <LinkButton to="/notebooks" variant="secondary">AI 노트북</LinkButton>}
    </Card>
  )
}
