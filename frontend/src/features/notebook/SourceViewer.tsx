import { useEffect } from 'react'
import type { ChunkView } from '@/api/types'
import { Button } from '@/components/ui'

/** 인용을 누르면 해당 자료의 원문 조각을 보여주는 패널 (모달) */
export function SourceViewer({ chunk, onClose }: { chunk: ChunkView | null; onClose: () => void }) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  if (!chunk) return null
  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center bg-slate-900/40 p-4 sm:items-center" onClick={onClose}>
      <div
        role="dialog"
        aria-label="출처 원문"
        className="max-h-[80vh] w-full max-w-2xl overflow-y-auto rounded-2xl bg-white p-6 shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4">
          <div>
            <p className="text-xs font-semibold text-brand-600">출처</p>
            <p className="font-bold">
              {chunk.sourceTitle} <span className="font-normal text-slate-400">{chunk.page}</span>
            </p>
          </div>
          <Button variant="ghost" size="sm" onClick={onClose}>
            닫기
          </Button>
        </div>
        <p className="mt-4 text-sm leading-relaxed whitespace-pre-wrap text-slate-700">{chunk.content}</p>
      </div>
    </div>
  )
}
