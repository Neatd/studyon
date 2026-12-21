import { describe, expect, it } from 'vitest'
import { createFocusAccumulator, formatClock, formatSpan, phaseAt, totalMs } from './togetherTimer'

const T0 = Date.UTC(2026, 11, 21, 12)
const MIN = 60_000
const plan = { startedAt: T0, focusMinutes: 25, breakMinutes: 5, rounds: 3 }

describe('phaseAt (서버 TogetherTimer 와 같은 규칙)', () => {
  it('마지막 라운드 뒤에는 휴식이 없다', () => {
    expect(totalMs(plan)).toBe(85 * MIN)
    expect(totalMs({ focusMinutes: 50, breakMinutes: 10, rounds: 1 })).toBe(50 * MIN)
  })

  it('몇 라운드의 집중/휴식인지와 끝나는 시각', () => {
    expect(phaseAt(plan, T0)).toEqual({ kind: 'FOCUS', round: 1, startedAt: T0, endsAt: T0 + 25 * MIN })
    expect(phaseAt(plan, T0 + 25 * MIN - 1).kind).toBe('FOCUS')
    expect(phaseAt(plan, T0 + 25 * MIN)).toEqual({ kind: 'BREAK', round: 1, startedAt: T0 + 25 * MIN, endsAt: T0 + 30 * MIN })
    expect(phaseAt(plan, T0 + 30 * MIN)).toMatchObject({ kind: 'FOCUS', round: 2 })
    expect(phaseAt(plan, T0 + 85 * MIN - 1)).toMatchObject({ kind: 'FOCUS', round: 3, endsAt: T0 + 85 * MIN })
    expect(phaseAt(plan, T0 + 85 * MIN)).toMatchObject({ kind: 'DONE', round: 3 })
    expect(phaseAt(plan, T0 - 3000)).toMatchObject({ kind: 'FOCUS', round: 1 })
  })
})

describe('시간 표시', () => {
  it('남은 시간은 초를 올려서', () => {
    expect(formatClock(25 * MIN)).toBe('25:00')
    expect(formatClock(25 * MIN - 1)).toBe('25:00')
    expect(formatClock(65_000)).toBe('1:05')
    expect(formatClock(-5)).toBe('0:00')
  })
  it('전체 길이', () => {
    expect(formatSpan(115 * MIN)).toBe('1시간 55분')
    expect(formatSpan(120 * MIN)).toBe('2시간')
    expect(formatSpan(50 * MIN)).toBe('50분')
  })
})

describe('createFocusAccumulator', () => {
  it('세는 동안만 더하고, 자리 비운 시간은 빠진다', () => {
    const acc = createFocusAccumulator()
    for (let s = 0; s <= 40; s++) acc.tick(T0 + s * 1000, true) // 40초
    for (let s = 41; s <= 100; s++) acc.tick(T0 + s * 1000, false) // 자리 비움
    for (let s = 101; s <= 131; s++) acc.tick(T0 + s * 1000, true) // 다시 30초 (101 은 시작점)
    expect(acc.take()).toEqual({ startedAt: T0, endedAt: T0 + 131_000, focusSeconds: 70 })
    expect(acc.take()).toBeNull()
  })

  it('1분이 안 되면 기록하지 않는다', () => {
    const acc = createFocusAccumulator()
    for (let s = 0; s <= 59; s++) acc.tick(T0 + s * 1000, true)
    expect(acc.ms).toBe(59_000)
    expect(acc.take()).toBeNull()
  })

  it('백그라운드 탭(1분에 한 번)은 그대로 세고, 잠든 노트북의 긴 간격은 90초만', () => {
    const acc = createFocusAccumulator()
    acc.tick(T0, true)
    acc.tick(T0 + 60_000, true) // 백그라운드 탭: 1분 뒤 깨어남
    acc.tick(T0 + 120_000, true)
    expect(acc.ms).toBe(120_000)
    acc.tick(T0 + 120_000 + 40 * 60_000, true) // 40분 동안 잠듦 → 90초만
    expect(acc.ms).toBe(210_000)
  })
})
