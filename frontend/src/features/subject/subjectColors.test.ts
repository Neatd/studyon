import { describe, expect, it } from 'vitest'
import { dDayLabel, nextSubjectColor, SUBJECT_COLORS } from './subjectColors'

describe('subjectColors', () => {
  it('아직 안 쓴 색을 먼저 고른다', () => {
    expect(nextSubjectColor([])).toBe(SUBJECT_COLORS[0])
    expect(nextSubjectColor([SUBJECT_COLORS[0]])).toBe(SUBJECT_COLORS[1])
  })

  it('모든 색을 쓰면 순환한다', () => {
    expect(nextSubjectColor([...SUBJECT_COLORS])).toBe(SUBJECT_COLORS[0])
  })

  it('D-day 를 표기한다', () => {
    expect(dDayLabel(0)).toBe('D-DAY')
    expect(dDayLabel(12)).toBe('D-12')
  })
})
