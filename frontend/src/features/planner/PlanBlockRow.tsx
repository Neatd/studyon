import { clsx } from 'clsx'
import type { PlanBlock } from '@/api/types'
import { LinkButton } from '@/components/ui'

/** 계획 블록 한 줄: 과목 색 · 과목 · 분 · 할 일 (+ 오늘이면 실제 공부한 시간 진행 막대) */
export function PlanBlockRow({ block, today }: { block: PlanBlock; today: boolean }) {
  if (block.kind === 'EXAM') {
    return (
      <li className="rounded-lg bg-rose-50 px-3 py-2 text-sm font-semibold text-rose-700">
        📝 {block.task}
      </li>
    )
  }
  const done = block.doneMinutes ?? 0
  const percent = block.minutes > 0 ? Math.min(100, Math.round((done / block.minutes) * 100)) : 0
  const finished = block.doneMinutes !== null && percent >= 100
  return (
    <li className={clsx('rounded-lg px-3 py-2', block.kind === 'REVIEW' ? 'bg-amber-50' : 'bg-slate-50')}>
      <div className="flex items-center gap-2 text-sm">
        <span className="h-2.5 w-2.5 shrink-0 rounded-full" style={{ backgroundColor: block.color ?? (block.kind === 'REVIEW' ? '#f59e0b' : '#94a3b8') }} />
        <span className={clsx('min-w-0 flex-1 truncate font-semibold', finished && 'text-slate-400 line-through')}>{block.subject}</span>
        <span className="shrink-0 text-xs text-slate-500 tabular-nums">{block.minutes}분</span>
        {today && block.kind === 'STUDY' && block.subjectId !== null && !finished && (
          <LinkButton to={`/focus?subject=${block.subjectId}`} size="sm" variant="ghost" className="shrink-0 px-2 py-0.5 text-xs">
            ▶ 시작
          </LinkButton>
        )}
        {today && block.kind === 'REVIEW' && (
          <LinkButton to="/review" size="sm" variant="ghost" className="shrink-0 px-2 py-0.5 text-xs">
            ▶ 복습
          </LinkButton>
        )}
      </div>
      <p className="mt-0.5 pl-4.5 text-xs text-slate-500">{block.task}</p>
      {block.doneMinutes !== null && (
        <div className="mt-1.5 flex items-center gap-2 pl-4.5">
          <span className="h-1.5 flex-1 overflow-hidden rounded-full bg-white">
            <span className={clsx('block h-full rounded-full', finished ? 'bg-emerald-500' : 'bg-brand-500')} style={{ width: `${percent}%` }} />
          </span>
          <span className="text-[11px] text-slate-500 tabular-nums">
            {finished ? '✓ 완료' : `${done}/${block.minutes}분`}
          </span>
        </div>
      )}
    </li>
  )
}
