import type { MindMapNode } from '@/api/types'

export interface PlacedNode {
  id: string
  topic: string
  depth: number
  x: number
  y: number
  width: number
  hasChildren: boolean
  collapsed: boolean
}

export interface MindMapEdge {
  from: PlacedNode
  to: PlacedNode
}

export const NODE_HEIGHT = 32
const ROW_GAP = 12
const COL_GAP = 48
const CHAR_WIDTH = 13 // 한글 13px 기준 대략
const PADDING_X = 24

/** 글자 수로 상자 너비를 어림 (한글·영문 섞여도 넘치지 않게 넉넉히) */
export function nodeWidth(topic: string, depth: number) {
  const chars = [...topic].reduce((w, ch) => w + ((ch.codePointAt(0) ?? 0) <= 0xff ? 0.6 : 1), 0)
  return Math.round(Math.max(56, chars * (depth === 0 ? CHAR_WIDTH + 2 : CHAR_WIDTH) + PADDING_X))
}

/**
 * 왼쪽에서 오른쪽으로 뻗는 마인드맵 배치.
 * - 세로: 보이는 잎(접힌 가지 포함)마다 한 줄, 부모는 자식들의 가운데
 * - 가로: 깊이마다 그 깊이에서 가장 넓은 상자만큼 열을 잡는다
 * id 는 경로("0.1.2")라 같은 이름이 여러 군데 있어도 겹치지 않는다.
 */
export function layoutMindMap(root: MindMapNode, collapsed: ReadonlySet<string>) {
  const nodes: PlacedNode[] = []
  const edges: MindMapEdge[] = []
  const colWidth: number[] = []

  // 1) 열 너비
  const measure = (n: MindMapNode, depth: number, id: string) => {
    colWidth[depth] = Math.max(colWidth[depth] ?? 0, nodeWidth(n.topic, depth))
    if (!collapsed.has(id)) n.children.forEach((c, i) => measure(c, depth + 1, `${id}.${i}`))
  }
  measure(root, 0, '0')
  const colX = colWidth.map((_, d) => colWidth.slice(0, d).reduce((sum, w) => sum + w + COL_GAP, 0))

  // 2) 세로 위치
  let row = 0
  const place = (n: MindMapNode, depth: number, id: string): PlacedNode => {
    const isCollapsed = collapsed.has(id) && n.children.length > 0
    const children = isCollapsed ? [] : n.children.map((c, i) => place(c, depth + 1, `${id}.${i}`))
    const y =
      children.length > 0
        ? (children[0].y + children[children.length - 1].y) / 2
        : row++ * (NODE_HEIGHT + ROW_GAP)
    const node: PlacedNode = {
      id,
      topic: n.topic,
      depth,
      x: colX[depth],
      y,
      width: nodeWidth(n.topic, depth),
      hasChildren: n.children.length > 0,
      collapsed: isCollapsed,
    }
    nodes.push(node)
    children.forEach((c) => edges.push({ from: node, to: c }))
    return node
  }
  place(root, 0, '0')

  const width = Math.max(...nodes.map((n) => n.x + n.width))
  const height = Math.max(NODE_HEIGHT, row * (NODE_HEIGHT + ROW_GAP) - ROW_GAP)
  return { nodes, edges, width, height }
}
