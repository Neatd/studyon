import type { GeneratedBy } from '@/api/types'

/** AI 로 만들었는지, AI 없이(자료 문장 기반) 만들었는지 */
export function GeneratedBadge({ by }: { by: GeneratedBy | null }) {
  if (!by) return null
  return by === 'AI' ? (
    <span className="rounded-full bg-violet-50 px-2 py-0.5 text-[11px] font-semibold text-violet-700">✨ AI</span>
  ) : (
    <span
      className="rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-semibold text-slate-500"
      title="AI 를 쓸 수 없어 자료 문장으로 만들었어요"
    >
      기본 모드
    </span>
  )
}
