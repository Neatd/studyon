import { describe, expect, it } from 'vitest'
import {
  averageMetrics,
  computeMetrics,
  evaluateMetrics,
  evaluatePosture,
  postureScore,
  smoothMetrics,
  type PoseLandmark,
} from './postureRules'

type Point = [number, number]

/** 코, 양 눈, 양 어깨 좌표만 채운 33개 랜드마크 배열을 만든다 */
function pose(
  nose: Point,
  left: Point,
  right: Point,
  opts: { visibility?: number; leftEye?: Point; rightEye?: Point } = {},
): PoseLandmark[] {
  const visibility = opts.visibility ?? 0.9
  const arr: PoseLandmark[] = Array.from({ length: 33 }, () => ({ x: 0.5, y: 0.5, visibility }))
  const leftEye = opts.leftEye ?? [nose[0] + 0.03, nose[1] - 0.03]
  const rightEye = opts.rightEye ?? [nose[0] - 0.03, nose[1] - 0.03]
  arr[0] = { x: nose[0], y: nose[1], visibility }
  arr[2] = { x: leftEye[0], y: leftEye[1], visibility }
  arr[5] = { x: rightEye[0], y: rightEye[1], visibility }
  arr[11] = { x: left[0], y: left[1], visibility }
  arr[12] = { x: right[0], y: right[1], visibility }
  return arr
}

const UPRIGHT = pose([0.5, 0.3], [0.65, 0.55], [0.35, 0.55])

describe('evaluatePosture', () => {
  it('어깨가 수평이고 고개가 중앙에 있으면 바른 자세', () => {
    const result = evaluatePosture(UPRIGHT)
    expect(result.status).toBe('good')
    expect(result.issues).toEqual([])
  })

  it('어깨가 기울어지면 SHOULDER_TILT (좌우 양방향 모두 감지)', () => {
    expect(evaluatePosture(pose([0.5, 0.3], [0.65, 0.62], [0.35, 0.5])).issues).toContain('SHOULDER_TILT')
    expect(evaluatePosture(pose([0.5, 0.3], [0.65, 0.5], [0.35, 0.62])).issues).toContain('SHOULDER_TILT')
  })

  it('두 눈의 높이가 다르면 HEAD_TILT', () => {
    const result = evaluatePosture(pose([0.5, 0.3], [0.65, 0.55], [0.35, 0.55], { leftEye: [0.53, 0.24], rightEye: [0.47, 0.29] }))
    expect(result.issues).toContain('HEAD_TILT')
  })

  it('고개가 옆으로 치우치면 HEAD_SIDE', () => {
    const result = evaluatePosture(pose([0.62, 0.3], [0.65, 0.55], [0.35, 0.55]))
    expect(result.status).toBe('bad')
    expect(result.issues).toContain('HEAD_SIDE')
  })

  it('고개가 어깨 가까이 내려오면 HEAD_DOWN', () => {
    expect(evaluatePosture(pose([0.5, 0.5], [0.65, 0.55], [0.35, 0.55])).issues).toContain('HEAD_DOWN')
  })

  it('어깨가 화면을 가득 채우면 TOO_CLOSE', () => {
    expect(evaluatePosture(pose([0.5, 0.2], [0.92, 0.6], [0.08, 0.6])).issues).toContain('TOO_CLOSE')
  })

  it('어깨가 보이지 않으면 판정하지 않는다', () => {
    expect(evaluatePosture(pose([0.5, 0.3], [0.65, 0.55], [0.35, 0.55], { visibility: 0.2 })).status).toBe('unknown')
    expect(evaluatePosture(undefined).status).toBe('unknown')
  })
})

describe('기준 자세(개인 보정)', () => {
  const baseline = computeMetrics(UPRIGHT)

  it('기준 대비 살짝 숙이면 개인 기준으로는 HEAD_DOWN', () => {
    const slightlyDown = pose([0.5, 0.42], [0.65, 0.55], [0.35, 0.55])
    expect(evaluatePosture(slightlyDown).status).toBe('good')
    expect(evaluatePosture(slightlyDown, baseline).issues).toContain('HEAD_DOWN')
  })

  it('기준보다 어깨 너비가 25% 이상 커지면 TOO_CLOSE', () => {
    const closer = pose([0.5, 0.25], [0.7, 0.6], [0.3, 0.6]) // 어깨 너비 0.3 → 0.4
    expect(evaluatePosture(closer, baseline).issues).toContain('TOO_CLOSE')
  })

  it('기준보다 어깨가 아래로 내려앉으면 SLOUCH (기준이 없으면 판정하지 않음)', () => {
    const slouched = pose([0.5, 0.36], [0.65, 0.64], [0.35, 0.64])
    expect(evaluatePosture(slouched).issues).not.toContain('SLOUCH')
    expect(evaluatePosture(slouched, baseline).issues).toContain('SLOUCH')
  })
})

describe('흔들림 보정 / 점수', () => {
  it('EMA 는 순간적인 튐을 줄인다', () => {
    const steady = computeMetrics(UPRIGHT)!
    const spike = { ...steady, shoulderTiltDeg: 20 }
    const smoothed = smoothMetrics(steady, spike)
    expect(smoothed.shoulderTiltDeg).toBeLessThan(8)
    expect(evaluateMetrics(smoothed).status).toBe('good')
  })

  it('기준 자세는 여러 프레임의 평균', () => {
    const a = computeMetrics(UPRIGHT)!
    const avg = averageMetrics([a, { ...a, neckRatio: a.neckRatio + 0.2 }])!
    expect(avg.neckRatio).toBeCloseTo(a.neckRatio + 0.1)
    expect(averageMetrics([])).toBeNull()
  })

  it('자세 점수는 바른 자세 시간 비율, 5초 미만이면 없음', () => {
    expect(postureScore(45_000, 60_000)).toBe(75)
    expect(postureScore(1_000, 3_000)).toBeNull()
  })
})
