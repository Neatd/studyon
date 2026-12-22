/**
 * 오프라인 보관함: 서버에 못 보낸 집중 기록을 이 기기(localStorage)에 모았다가, 연결되면 차례로 올린다.
 *
 * - 기록마다 clientId(UUID)를 붙여 보낸다. 응답을 못 받고 끊겨 다시 보내도 서버가 한 번만 저장한다.
 * - 기록에는 주인(memberId)을 적어, 같은 기기에서 다른 사람이 로그인해도 그 사람 계정으로 올라가지 않는다.
 * - 저장 공간을 못 쓰는 환경(사생활 보호 모드 등)이면 보관하지 못한다 → 호출한 쪽에서 실패로 처리.
 */
import axios from 'axios'

export interface StudyLogBody {
  studyId?: number
  startedAt: string
  endedAt: string
  focusSeconds: number
  postureWarnings: number
  postureScore?: number
  postureIssues?: Partial<Record<string, number>>
  subjectId?: number
  clientId?: string
}

export interface PendingLog {
  clientId: string
  memberId: number
  body: StudyLogBody
  queuedAt: string
}

const KEY = 'studyon.outbox.v1'
const EVENT = 'studyon:outbox'
/** 너무 오래 쌓이지 않게 (한 사람이 오프라인으로 몇 주를 쓰는 경우는 드묾) */
const MAX_ITEMS = 200

export function newClientId(): string {
  // https 가 아니면 randomUUID 가 없다 (휴대폰으로 개발 서버에 붙을 때)
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  const bytes: Uint8Array = crypto.getRandomValues(new Uint8Array(16))
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-4${hex.slice(13, 16)}-a${hex.slice(17, 20)}-${hex.slice(20, 32)}`
}

function read(): PendingLog[] {
  try {
    const raw = localStorage.getItem(KEY)
    const list = raw ? (JSON.parse(raw) as unknown) : []
    return Array.isArray(list) ? (list as PendingLog[]).filter((p) => p && typeof p.clientId === 'string' && p.body) : []
  } catch {
    return []
  }
}

function write(list: PendingLog[]): boolean {
  try {
    if (list.length === 0) localStorage.removeItem(KEY)
    else localStorage.setItem(KEY, JSON.stringify(list.slice(-MAX_ITEMS)))
    window.dispatchEvent(new Event(EVENT))
    return true
  } catch {
    return false
  }
}

export function pendingFor(memberId: number | undefined): PendingLog[] {
  return memberId === undefined ? [] : read().filter((p) => p.memberId === memberId)
}

/** 보관했으면 true */
export function enqueue(memberId: number, body: StudyLogBody & { clientId: string }): boolean {
  const list = read().filter((p) => p.clientId !== body.clientId)
  list.push({ clientId: body.clientId, memberId, body, queuedAt: new Date().toISOString() })
  return write(list)
}

export function remove(clientId: string) {
  write(read().filter((p) => p.clientId !== clientId))
}

export function onOutboxChange(listener: () => void): () => void {
  const onStorage = (e: StorageEvent) => e.key === KEY && listener()
  window.addEventListener(EVENT, listener)
  window.addEventListener('storage', onStorage) // 다른 탭에서 바뀐 것도
  return () => {
    window.removeEventListener(EVENT, listener)
    window.removeEventListener('storage', onStorage)
  }
}

/**
 * 다시 보내면 될 실패인가: 연결 끊김(응답 없음), 시간 초과, 서버 과부하·오류,
 * 로그인이 풀림(401: 다시 로그인하면 올라감). 나머지 4xx(잘못된 기록·권한)는 다시 보내도 같으므로 보관하지 않는다.
 */
export function isRetryable(error: unknown): boolean {
  if (!axios.isAxiosError(error)) return false
  const status = error.response?.status
  return status === undefined || status === 401 || status === 408 || status === 429 || status >= 500
}

export interface FlushResult {
  sent: number
  rejected: number
  /** 연결이 다시 끊기는 등으로 남은 것 */
  left: number
}

let flushing: Promise<FlushResult> | null = null

/**
 * 이 회원의 보관 기록을 오래된 것부터 하나씩 올린다. 동시에 두 번 돌지 않는다 (탭 하나 안에서).
 * 다른 탭이 같은 기록을 동시에 보내도 clientId 로 서버가 한 번만 저장한다.
 */
export function flushOutbox(memberId: number, send: (body: StudyLogBody) => Promise<unknown>): Promise<FlushResult> {
  if (flushing) return flushing
  flushing = (async () => {
    const result: FlushResult = { sent: 0, rejected: 0, left: 0 }
    const items = pendingFor(memberId)
    for (let i = 0; i < items.length; i++) {
      const item = items[i]
      try {
        await send({ ...item.body, clientId: item.clientId })
        remove(item.clientId)
        result.sent++
      } catch (e) {
        if (isRetryable(e)) {
          result.left = items.length - i
          break
        }
        // 서버가 받지 않는 기록 (예: 그사이 탈퇴한 스터디) → 버린다
        remove(item.clientId)
        result.rejected++
      }
    }
    return result
  })().finally(() => {
    flushing = null
  })
  return flushing
}
