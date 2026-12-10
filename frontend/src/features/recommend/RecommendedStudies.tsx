import { useQuery } from '@tanstack/react-query'
import { toast } from 'sonner'
import { getErrorMessage } from '@/api/client'
import { useJoinStudy } from '@/api/mutations'
import { recommendedQuery } from '@/api/queries'
import { Badge, Button, Card } from '@/components/ui'
import { Link } from 'react-router'

/** 관심 분야·최근 활동량 기반 추천 스터디 (추천 이유를 함께 보여줘 클릭할 이유를 준다) */
export function RecommendedStudies({ limit = 4, compact = false }: { limit?: number; compact?: boolean }) {
  const { data = [], isPending } = useQuery(recommendedQuery)
  const join = useJoinStudy()

  if (isPending) return null
  if (data.length === 0) {
    return (
      <Card>
        <p className="py-4 text-center text-sm text-slate-400">
          지금 가입할 수 있는 스터디가 없어요.{' '}
          <Link to="/studies/new" className="font-semibold text-brand-600 underline">
            직접 만들어보세요
          </Link>
        </p>
      </Card>
    )
  }

  return (
    <div className={compact ? 'space-y-3' : 'grid gap-3 sm:grid-cols-2'}>
      {data.slice(0, limit).map(({ study, reasons }) => (
        <Card key={study.id} className="flex flex-col gap-2 p-4">
          <div className="flex items-start justify-between gap-2">
            <Link to={`/studies/${study.id}`} className="min-w-0">
              <p className="truncate font-bold hover:text-brand-700">{study.name}</p>
              <p className="line-clamp-1 text-sm text-slate-500">{study.description}</p>
            </Link>
            <Badge>{study.category.label}</Badge>
          </div>
          <div className="flex flex-wrap gap-1">
            {reasons.map((r) => (
              <span key={r} className="rounded-full bg-brand-50 px-2 py-0.5 text-xs text-brand-700">
                {r}
              </span>
            ))}
          </div>
          <div className="mt-auto flex items-center justify-between pt-1 text-xs text-slate-400">
            <span>
              {study.memberCount}/{study.maxMembers}명 · 스터디장 {study.leader.nickname}
            </span>
            <Button
              size="sm"
              variant="secondary"
              loading={join.isPending && join.variables === study.id}
              onClick={() =>
                join.mutate(study.id, {
                  onSuccess: () => toast.success(`'${study.name}'에 가입했어요!`),
                  onError: (e) => toast.error(getErrorMessage(e)),
                })
              }
            >
              가입
            </Button>
          </div>
        </Card>
      ))}
    </div>
  )
}
