import { AxiosError, AxiosHeaders, type AxiosResponse } from 'axios'
import { beforeEach, describe, expect, it } from 'vitest'
import { enqueue, flushOutbox, isRetryable, newClientId, pendingFor, type StudyLogBody } from './outbox'

// node 환경: 브라우저의 localStorage·이벤트만 흉내
const store = new Map<string, string>()
Object.assign(globalThis, {
  localStorage: {
    getItem: (k: string) => store.get(k) ?? null,
    setItem: (k: string, v: string) => void store.set(k, v),
    removeItem: (k: string) => void store.delete(k),
  },
  window: { dispatchEvent: () => true, addEventListener: () => undefined, removeEventListener: () => undefined },
})

const body = (minutes: number): StudyLogBody & { clientId: string } => ({
  clientId: newClientId(),
  startedAt: '2026-12-21T01:00:00.000Z',
  endedAt: `2026-12-21T01:${String(minutes).padStart(2, '0')}:00.000Z`,
  focusSeconds: minutes * 60,
  postureWarnings: 0,
})

const httpError = (status?: number) =>
  new AxiosError('fail', status ? 'ERR_BAD_RESPONSE' : 'ERR_NETWORK', undefined, undefined,
    status ? ({ status, data: {}, statusText: '', headers: {}, config: { headers: new AxiosHeaders() } } as AxiosResponse) : undefined)

describe('오프라인 보관함', () => {
  beforeEach(() => store.clear())

  it('기록마다 다른 UUID 를 붙인다', () => {
    const a = newClientId()
    expect(a).toMatch(/^[0-9a-f-]{36}$/)
    expect(newClientId()).not.toBe(a)
  })

  it('주인(회원)별로 따로 보관해서, 다른 사람이 로그인해도 그 사람 기록으로 올라가지 않는다', () => {
    enqueue(1, body(10))
    enqueue(1, body(20))
    enqueue(2, body(30))
    expect(pendingFor(1)).toHaveLength(2)
    expect(pendingFor(2)).toHaveLength(1)
    expect(pendingFor(undefined)).toHaveLength(0)
  })

  it('같은 기록을 두 번 넣어도 하나', () => {
    const b = body(10)
    enqueue(1, b)
    enqueue(1, b)
    expect(pendingFor(1)).toHaveLength(1)
  })

  it('오래된 것부터 올리고, 다시 끊기면 남은 것은 그대로 둔다', async () => {
    const first = body(10)
    const second = body(20)
    const third = body(30)
    for (const b of [first, second, third]) enqueue(1, b)
    const sent: string[] = []
    const result = await flushOutbox(1, async (b) => {
      if (b.clientId === third.clientId) throw httpError() // 연결 끊김
      sent.push(b.clientId!)
    })
    expect(sent).toEqual([first.clientId, second.clientId])
    expect(result).toEqual({ sent: 2, rejected: 0, left: 1 })
    expect(pendingFor(1).map((p) => p.clientId)).toEqual([third.clientId])
  })

  it('서버가 받지 않는 기록(4xx)은 버리고, 로그인이 풀린 것(401)은 남긴다', async () => {
    const bad = body(10)
    const later = body(20)
    enqueue(1, bad)
    enqueue(1, later)
    const result = await flushOutbox(1, async (b) => {
      throw httpError(b.clientId === bad.clientId ? 403 : 401)
    })
    expect(result).toEqual({ sent: 0, rejected: 1, left: 1 })
    expect(pendingFor(1).map((p) => p.clientId)).toEqual([later.clientId])
  })

  it('다시 보내면 될 실패: 연결 끊김·시간 초과·서버 오류·로그인 만료', () => {
    expect(isRetryable(httpError())).toBe(true)
    expect(isRetryable(httpError(503))).toBe(true)
    expect(isRetryable(httpError(429))).toBe(true)
    expect(isRetryable(httpError(401))).toBe(true)
    expect(isRetryable(httpError(400))).toBe(false)
    expect(isRetryable(new Error('x'))).toBe(false)
  })
})
