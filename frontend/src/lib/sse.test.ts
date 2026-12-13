import { describe, expect, it } from 'vitest'
import { createSseParser } from './sse'

describe('SSE 파서', () => {
  it('이벤트 이름과 데이터를 꺼낸다 (스프링 SseEmitter 형식)', () => {
    const parse = createSseParser()
    expect(parse('event:delta\ndata:{"t":"안녕"}\n\nevent:done\ndata:{"id":1}\n\n')).toEqual([
      { event: 'delta', data: '{"t":"안녕"}' },
      { event: 'done', data: '{"id":1}' },
    ])
  })

  it('이벤트가 조각 사이에서 끊겨도 이어 붙인다', () => {
    const parse = createSseParser()
    expect(parse('event: delta\ndata: {"t":"인덱')).toEqual([])
    expect(parse('스"}\r\n\r\n')).toEqual([{ event: 'delta', data: '{"t":"인덱스"}' }])
  })

  it('주석과 데이터 없는 이벤트는 건너뛰고, 여러 data 줄은 줄바꿈으로 합친다', () => {
    const parse = createSseParser()
    expect(parse(': ping\n\nevent: x\n\ndata: a\ndata: b\n\n')).toEqual([{ event: 'message', data: 'a\nb' }])
  })
})
