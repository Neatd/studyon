import { Link } from 'react-router'
import type { StudySummary } from '@/api/types'
import { Badge } from './ui'

export function StudyCard({ study }: { study: StudySummary }) {
  const ratio = Math.min(100, Math.round((study.memberCount / study.maxMembers) * 100))
  return (
    <Link
      to={`/studies/${study.id}`}
      className="group flex flex-col rounded-2xl bg-white p-5 shadow-sm ring-1 ring-slate-100 transition hover:-translate-y-0.5 hover:shadow-md hover:ring-brand-100"
    >
      <div className="flex items-center justify-between gap-2">
        <Badge>{study.category.label}</Badge>
        {study.full && <Badge tone="slate">모집 마감</Badge>}
      </div>
      <h3 className="mt-3 line-clamp-1 font-bold text-slate-900 group-hover:text-brand-700">{study.name}</h3>
      <p className="mt-1 line-clamp-2 min-h-10 text-sm text-slate-500">{study.description}</p>
      <div className="mt-4 space-y-1.5">
        <div className="flex justify-between text-xs text-slate-500">
          <span>스터디장 {study.leader.nickname}</span>
          <span>
            {study.memberCount} / {study.maxMembers}명
          </span>
        </div>
        <div className="h-1.5 overflow-hidden rounded-full bg-slate-100">
          <div className="h-full rounded-full bg-brand-500" style={{ width: `${ratio}%` }} />
        </div>
      </div>
    </Link>
  )
}
