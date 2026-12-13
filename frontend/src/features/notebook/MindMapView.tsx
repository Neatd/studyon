import { clsx } from 'clsx'
import { useEffect, useMemo, useState } from 'react'
import type { MindMapNode } from '@/api/types'
import { Button } from '@/components/ui'
import { layoutMindMap, NODE_HEIGHT } from './mindMapLayout'

const DEPTH_STYLE = [
  'fill-brand-600 text-white',
  'fill-brand-100 text-brand-800',
  'fill-white text-slate-700',
  'fill-slate-50 text-slate-600',
] as const

/**
 * 자료의 개념 구조 (NotebookLM 마인드맵처럼).
 * 주제를 누르면 그 주제를 노트북에 물어보고, 오른쪽 동그라미로 가지를 접고 편다.
 */
export function MindMapView({ root, onAsk, onClose }: { root: MindMapNode; onAsk: (q: string) => void; onClose: () => void }) {
  const [collapsed, setCollapsed] = useState<ReadonlySet<string>>(() => new Set())
  const { nodes, edges, width, height } = useMemo(() => layoutMindMap(root, collapsed), [root, collapsed])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  const toggle = (id: string) =>
    setCollapsed((prev) => {
      const next = new Set(prev)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })

  const pad = 16
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4" onClick={onClose}>
      <div
        role="dialog"
        aria-label="마인드맵"
        className="flex max-h-[90vh] w-full max-w-6xl flex-col rounded-2xl bg-white shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between gap-4 border-b border-slate-100 px-5 py-3">
          <div>
            <p className="font-bold">🧠 마인드맵</p>
            <p className="text-xs text-slate-400">주제를 누르면 노트북에 물어봐요 · ○ 를 누르면 가지를 접어요</p>
          </div>
          <Button variant="ghost" size="sm" onClick={onClose}>
            닫기
          </Button>
        </div>
        <div className="overflow-auto p-4">
          <svg className="mx-auto block" width={width + pad * 2 + 20} height={height + pad * 2} role="tree" aria-label={`${root.topic} 마인드맵`}>
            <g transform={`translate(${pad},${pad})`}>
              {edges.map(({ from, to }) => {
                const x1 = from.x + from.width
                const y1 = from.y + NODE_HEIGHT / 2
                const x2 = to.x
                const y2 = to.y + NODE_HEIGHT / 2
                const mid = (x1 + x2) / 2
                return (
                  <path
                    key={`${from.id}-${to.id}`}
                    d={`M${x1},${y1} C${mid},${y1} ${mid},${y2} ${x2},${y2}`}
                    className="fill-none stroke-brand-200"
                    strokeWidth={2}
                  />
                )
              })}
              {nodes.map((n) => {
                const style = DEPTH_STYLE[Math.min(n.depth, DEPTH_STYLE.length - 1)]
                return (
                  <g key={n.id} transform={`translate(${n.x},${n.y})`} role="treeitem" aria-expanded={n.hasChildren ? !n.collapsed : undefined}>
                    <g
                      className="cursor-pointer"
                      role="button"
                      tabIndex={0}
                      aria-label={`${n.topic} 물어보기`}
                      onClick={() => onAsk(`'${n.topic}'에 대해 자료를 바탕으로 설명해줘`)}
                      onKeyDown={(e) => e.key === 'Enter' && onAsk(`'${n.topic}'에 대해 자료를 바탕으로 설명해줘`)}
                    >
                      <rect
                        width={n.width}
                        height={NODE_HEIGHT}
                        rx={NODE_HEIGHT / 2}
                        className={clsx(style.split(' ')[0], n.depth >= 2 && 'stroke-slate-200', 'transition hover:opacity-80')}
                        strokeWidth={n.depth >= 2 ? 1 : 0}
                      />
                      <text
                        x={n.width / 2}
                        y={NODE_HEIGHT / 2}
                        dominantBaseline="central"
                        textAnchor="middle"
                        className={clsx('pointer-events-none fill-current text-[13px]', style.split(' ')[1], n.depth === 0 && 'font-bold')}
                      >
                        {n.topic}
                      </text>
                    </g>
                    {n.hasChildren && n.depth > 0 && (
                      <g
                        className="cursor-pointer"
                        role="button"
                        tabIndex={0}
                        aria-label={`${n.topic} ${n.collapsed ? '펼치기' : '접기'}`}
                        onClick={() => toggle(n.id)}
                        onKeyDown={(e) => e.key === 'Enter' && toggle(n.id)}
                        transform={`translate(${n.width + 8},${NODE_HEIGHT / 2})`}
                      >
                        <circle r={7} className="fill-white stroke-brand-300" strokeWidth={1.5} />
                        <text textAnchor="middle" dominantBaseline="central" className="pointer-events-none fill-brand-600 text-[11px] font-bold">
                          {n.collapsed ? '+' : '−'}
                        </text>
                      </g>
                    )}
                  </g>
                )
              })}
            </g>
          </svg>
        </div>
      </div>
    </div>
  )
}
