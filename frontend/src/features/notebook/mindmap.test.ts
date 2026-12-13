import { describe, expect, it } from 'vitest'
import { buildAudioScript, splitSentences } from './audioScript'
import { layoutMindMap, NODE_HEIGHT, nodeWidth } from './mindMapLayout'

const tree = {
  topic: '데이터베이스',
  children: [
    { topic: '트랜잭션', children: [{ topic: 'ACID', children: [] }, { topic: '격리 수준', children: [] }] },
    { topic: '인덱스', children: [{ topic: 'B-Tree', children: [] }] },
  ],
}

describe('마인드맵 배치', () => {
  it('부모는 자식들의 가운데, 깊이마다 오른쪽 열로', () => {
    const { nodes, edges } = layoutMindMap(tree, new Set())
    const byTopic = Object.fromEntries(nodes.map((n) => [n.topic, n]))
    expect(nodes).toHaveLength(6)
    expect(edges).toHaveLength(5)
    expect(byTopic['트랜잭션'].y).toBe((byTopic['ACID'].y + byTopic['격리 수준'].y) / 2)
    expect(byTopic['트랜잭션'].x).toBeGreaterThan(byTopic['데이터베이스'].x + byTopic['데이터베이스'].width)
    expect(byTopic['ACID'].x).toBe(byTopic['B-Tree'].x) // 같은 깊이는 같은 열
    // 잎끼리 겹치지 않는다
    expect(byTopic['격리 수준'].y - byTopic['ACID'].y).toBeGreaterThanOrEqual(NODE_HEIGHT)
  })

  it('접은 가지는 자식을 숨기고 한 줄만 차지한다', () => {
    const open = layoutMindMap(tree, new Set())
    const folded = layoutMindMap(tree, new Set(['0.0']))
    expect(folded.nodes.map((n) => n.topic)).not.toContain('ACID')
    expect(folded.nodes.find((n) => n.topic === '트랜잭션')?.collapsed).toBe(true)
    expect(folded.height).toBeLessThan(open.height)
  })

  it('한글이 영문보다 넓게 잡힌다', () => {
    expect(nodeWidth('교착상태', 1)).toBeGreaterThan(nodeWidth('ACID', 1))
  })
})

describe('오디오 요약 대본', () => {
  it('요약 → 핵심(첫째, 둘째) → 용어 순으로, 출처 번호와 기호는 읽지 않는다', () => {
    const script = buildAudioScript(
      {
        summary: '트랜잭션은 작업 단위다 [1]. 인덱스는 검색을 빠르게 해요.',
        keyPoints: ['**ACID** 를 기억', '인덱스는 쓰기 비용이 든다'],
        terms: [{ term: 'ACID', definition: '원자성·일관성·격리성·지속성' }],
      },
      'DB',
    )
    expect(script[0]).toContain('DB')
    expect(script).toContain('트랜잭션은 작업 단위다.')
    expect(script).toContain('첫째, ACID 를 기억')
    expect(script).toContain('둘째, 인덱스는 쓰기 비용이 든다')
    expect(script.join(' ')).not.toMatch(/\[\d]|\*/)
  })

  it('문장 단위로 나눈다', () => {
    expect(splitSentences('가나다. 라마바요. 사아자!')).toEqual(['가나다.', '라마바요.', '사아자!'])
  })
})
