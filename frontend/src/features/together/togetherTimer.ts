import type { TogetherPhaseKind } from '@/api/types'

/**
 * 공용 뽀모도로의 "지금" 계산 — 서버의 TogetherTimer.java 와 같은 규칙.
 * 서버는 시작 시각과 설정만 알려 주고, 남은 시간은 각 브라우저가 (서버 시계로 보정해서) 계산한다.
 * 마지막 라운드 뒤에는 휴식이 없다.
 */
export interface TogetherPlan {
  startedAt: number
  focusMinutes: number
  breakMinutes: number
  rounds: number
}

export interface TogetherPhase {
  kind: TogetherPhaseKind
  round: number
  startedAt: number
  endsAt: number
}

const MINUTE = 60_000

export function totalMs(plan: Omit<TogetherPlan, 'startedAt'>): number {
  return (plan.focusMinutes * plan.rounds + plan.breakMinutes * (plan.rounds - 1)) * MINUTE
}

export function phaseAt(plan: TogetherPlan, now: number): TogetherPhase {
  const end = plan.startedAt + totalMs(plan)
  if (now >= end) return { kind: 'DONE', round: plan.rounds, startedAt: end, endsAt: end }
  const elapsed = Math.max(0, now - plan.startedAt)
  const focus = plan.focusMinutes * MINUTE
  const cycle = focus + plan.breakMinutes * MINUTE
  const index = Math.floor(elapsed / cycle)
  const roundStart = plan.startedAt + index * cycle
  if (elapsed % cycle < focus) return { kind: 'FOCUS', round: index + 1, startedAt: roundStart, endsAt: roundStart + focus }
  return { kind: 'BREAK', round: index + 1, startedAt: roundStart + focus, endsAt: roundStart + cycle }
}

/** 남은 시간 "24:59" (초는 올림: 시작하자마자 25:00) */
export function formatClock(ms: number): string {
  const total = Math.max(0, Math.ceil(ms / 1000))
  const m = Math.floor(total / 60)
  const s = total % 60
  return `${m}:${String(s).padStart(2, '0')}`
}

/** "1시간 55분", "50분" */
export function formatSpan(ms: number): string {
  const minutes = Math.round(ms / MINUTE)
  const h = Math.floor(minutes / 60)
  const m = minutes % 60
  if (h === 0) return `${m}분`
  return m === 0 ? `${h}시간` : `${h}시간 ${m}분`
}

/**
 * 함께 집중하는 동안 "실제로 자리에 있던" 집중 시간 모으기.
 * 1초마다 tick(지금, 세고 있는지). 실제 시각 차이로 더한다.
 * 크롬은 백그라운드 탭의 타이머를 1분에 한 번으로 늦추므로 한 번에 90초까지는 그대로 더하고,
 * 그보다 긴 간격(노트북 덮개를 닫아 잠든 시간 등)은 90초만 인정한다.
 * take(): 1분 이상 모였으면 기록할 값을 돌려주고 비운다.
 */
export const MIN_RECORD_MS = 60_000
const MAX_STEP_MS = 90_000

export interface FocusPiece {
  startedAt: number
  endedAt: number
  focusSeconds: number
}

export function createFocusAccumulator() {
  let ms = 0
  let firstAt: number | null = null
  let lastAt: number | null = null
  let lastTick: number | null = null

  return {
    tick(now: number, counting: boolean) {
      if (counting) {
        if (lastTick !== null) {
          ms += Math.min(Math.max(0, now - lastTick), MAX_STEP_MS)
          lastAt = now
        }
        if (firstAt === null) firstAt = now
        lastTick = now
      } else {
        lastTick = null
      }
    },
    get ms() {
      return ms
    },
    take(): FocusPiece | null {
      const piece =
        ms >= MIN_RECORD_MS && firstAt !== null && lastAt !== null
          ? { startedAt: firstAt, endedAt: lastAt, focusSeconds: Math.floor(ms / 1000) }
          : null
      ms = 0
      firstAt = null
      lastAt = null
      lastTick = null
      return piece
    },
  }
}
