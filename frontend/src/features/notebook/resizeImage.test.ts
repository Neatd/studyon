import { describe, expect, it } from 'vitest'
import { fitWithin } from './resizeImage'

describe('fitWithin', () => {
  it('긴 변을 기준으로 비율을 유지하며 줄인다', () => {
    expect(fitWithin(4032, 3024, 2000)).toEqual({ width: 2000, height: 1500 })
    expect(fitWithin(3024, 4032, 2000)).toEqual({ width: 1500, height: 2000 })
  })
  it('이미 작으면 그대로 둔다', () => {
    expect(fitWithin(1200, 800, 2000)).toEqual({ width: 1200, height: 800 })
    expect(fitWithin(0, 0, 2000)).toEqual({ width: 0, height: 0 })
  })
})
