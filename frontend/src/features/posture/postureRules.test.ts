import { describe, expect, it } from 'vitest'
import { evaluatePosture, type PoseLandmark } from './postureRules'

/** 코와 양 어깨 좌표만 채운 33개 랜드마크 배열을 만든다 */
function pose(nose: [number, number], left: [number, number], right: [number, number], visibility = 0.9): PoseLandmark[] {
  const arr: PoseLandmark[] = Array.from({ length: 33 }, () => ({ x: 0.5, y: 0.5, visibility }))
  arr[0] = { x: nose[0], y: nose[1], visibility }
  arr[11] = { x: left[0], y: left[1], visibility }
  arr[12] = { x: right[0], y: right[1], visibility }
  return arr
}

describe('evaluatePosture', () => {
  it('어깨가 수평이고 고개가 중앙에 있으면 바른 자세', () => {
    const result = evaluatePosture(pose([0.5, 0.3], [0.65, 0.55], [0.35, 0.55]))
    expect(result.status).toBe('good')
    expect(result.issues).toEqual([])
  })

  it('어깨가 기울어지면 SHOULDER_TILT (좌우 양방향 모두 감지)', () => {
    expect(evaluatePosture(pose([0.5, 0.3], [0.65, 0.62], [0.35, 0.5])).issues).toContain('SHOULDER_TILT')
    expect(evaluatePosture(pose([0.5, 0.3], [0.65, 0.5], [0.35, 0.62])).issues).toContain('SHOULDER_TILT')
  })

  it('고개가 옆으로 치우치면 HEAD_SIDE', () => {
    const result = evaluatePosture(pose([0.62, 0.3], [0.65, 0.55], [0.35, 0.55]))
    expect(result.status).toBe('bad')
    expect(result.issues).toContain('HEAD_SIDE')
  })

  it('고개가 어깨 가까이 내려오면 HEAD_DOWN', () => {
    const result = evaluatePosture(pose([0.5, 0.5], [0.65, 0.55], [0.35, 0.55]))
    expect(result.issues).toContain('HEAD_DOWN')
  })

  it('기준 자세를 잡으면 개인 체형 기준으로 판정한다', () => {
    const upright = evaluatePosture(pose([0.5, 0.3], [0.65, 0.55], [0.35, 0.55]))
    // 기준 대비 살짝 숙인 정도: 절대 기준으로는 통과하지만 개인 기준으로는 HEAD_DOWN
    const slightlyDown = pose([0.5, 0.42], [0.65, 0.55], [0.35, 0.55])
    expect(evaluatePosture(slightlyDown).status).toBe('good')
    expect(evaluatePosture(slightlyDown, upright.metrics).issues).toContain('HEAD_DOWN')
  })

  it('어깨가 보이지 않으면 판정하지 않는다', () => {
    expect(evaluatePosture(pose([0.5, 0.3], [0.65, 0.55], [0.35, 0.55], 0.2)).status).toBe('unknown')
    expect(evaluatePosture(undefined).status).toBe('unknown')
  })
})
