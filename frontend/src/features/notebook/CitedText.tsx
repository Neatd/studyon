import type { Citation } from '@/api/types'

/** 본문의 [1] [2] 를 눌러 볼 수 있는 출처 칩으로 바꿔 보여준다 (HTML 로 해석하지 않음 → XSS 안전) */
export function CitedText({
  text,
  citations,
  onCite,
}: {
  text: string
  citations: Citation[]
  onCite: (citation: Citation) => void
}) {
  const byIndex = new Map(citations.map((c) => [c.index, c]))
  const parts = text.split(/(\[\d{1,2}\])/g)
  return (
    <p className="text-sm leading-relaxed whitespace-pre-wrap">
      {parts.map((part, i) => {
        const match = part.match(/^\[(\d{1,2})\]$/)
        const citation = match ? byIndex.get(Number(match[1])) : undefined
        if (!citation) return <span key={i}>{match ? '' : part}</span>
        return (
          <button
            key={i}
            type="button"
            onClick={() => onCite(citation)}
            title={`${citation.sourceTitle} ${citation.page}`}
            className="mx-0.5 inline-flex h-5 min-w-5 items-center justify-center rounded-full bg-brand-100 px-1.5 align-text-top text-[11px] font-bold text-brand-700 hover:bg-brand-200"
          >
            {citation.index}
          </button>
        )
      })}
    </p>
  )
}
