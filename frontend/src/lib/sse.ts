/** Server-Sent Events 한 건 */
export interface SseEvent {
  event: string
  data: string
}

/**
 * fetch 스트림으로 받은 SSE 텍스트를 이벤트 단위로 자른다.
 * (EventSource 는 GET 만 되고 Authorization 헤더를 못 붙여서 POST + fetch 로 직접 읽는다)
 * 조각이 이벤트 중간에서 끊겨 와도 다음 조각과 이어 붙여 처리한다.
 */
export function createSseParser() {
  let buffer = ''
  return (chunk: string): SseEvent[] => {
    buffer += chunk.replace(/\r\n?/g, '\n')
    const events: SseEvent[] = []
    let boundary = buffer.indexOf('\n\n')
    while (boundary >= 0) {
      const block = buffer.slice(0, boundary)
      buffer = buffer.slice(boundary + 2)
      let event = 'message'
      const data: string[] = []
      for (const line of block.split('\n')) {
        if (line.startsWith(':')) continue // 주석(keep-alive)
        const colon = line.indexOf(':')
        const field = colon < 0 ? line : line.slice(0, colon)
        let value = colon < 0 ? '' : line.slice(colon + 1)
        if (value.startsWith(' ')) value = value.slice(1)
        if (field === 'event') event = value
        else if (field === 'data') data.push(value)
      }
      if (data.length > 0) events.push({ event, data: data.join('\n') })
      boundary = buffer.indexOf('\n\n')
    }
    return events
  }
}
