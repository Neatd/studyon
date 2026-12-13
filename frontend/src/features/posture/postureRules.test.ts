import { describe, expect, it } from 'vitest'
import {
  averageMetrics,
  computeDepthMetrics,
  computeMetrics,
  DEFAULT_THRESHOLDS,
  evaluateMetrics,
  personalizeThresholds,
  postureQuality,
  type PostureMetrics,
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

/** 월드 랜드마크(미터): 어깨 너비 0.4m, 귀는 어깨보다 forward 미터만큼 카메라 쪽 */
function world(forward: number): PoseLandmark[] {
  const arr: PoseLandmark[] = Array.from({ length: 33 }, () => ({ x: 0, y: 0, z: 0 }))
  arr[11] = { x: 0.2, y: -0.4, z: 0 }
  arr[12] = { x: -0.2, y: -0.4, z: 0 }
  arr[7] = { x: 0.07, y: -0.6, z: -forward }
  arr[8] = { x: -0.07, y: -0.6, z: -forward }
  return arr
}

const BASE: PostureMetrics = {
  shoulderTiltDeg: 1,
  headTiltDeg: 1,
  headOffsetRatio: 0.05,
  neckRatio: 0.8,
  shoulderWidth: 0.3,
  shoulderY: 0.55,
  headForward: 0.1,
  distanceCm: 60,
}

describe('3D 깊이 지표', () => {
  it('귀가 어깨보다 앞으로 나올수록 headForward 가 커진다', () => {
    const upright = computeDepthMetrics(world(0.02), 0.3)
    const forward = computeDepthMetrics(world(0.12), 0.3)
    expect(upright.headForward).toBeCloseTo(0.05, 2)
    expect(forward.headForward).toBeCloseTo(0.3, 2)
  })

  it('화면 속 어깨가 넓을수록(가까울수록) 거리가 짧게 추정된다', () => {
    const far = computeDepthMetrics(world(0), 0.5).distanceCm!
    const near = computeDepthMetrics(world(0), 0.8).distanceCm!
    expect(far).toBeGreaterThan(near)
    // 0.4m 어깨가 화면 너비의 절반이면 약 63cm (화각 65°: 화면 폭 = 2·d·tan32.5°)
    expect(far).toBeGreaterThan(55)
    expect(far).toBeLessThan(70)
    expect(near).toBeLessThan(45)
  })

  it('깊이가 없으면 null', () => {
    expect(computeDepthMetrics(null, 0.3)).toEqual({ headForward: null, distanceCm: null })
    expect(computeMetrics(UPRIGHT)?.headForward).toBeNull()
  })
})

describe('머리 앞으로 내밂 (FORWARD_HEAD)', () => {
  it('기준 자세보다 머리가 확실히 앞으로 나오면 경고', () => {
    expect(evaluateMetrics({ ...BASE, headForward: 0.35 }, BASE).issues).toContain('FORWARD_HEAD')
    expect(evaluateMetrics({ ...BASE, headForward: 0.2 }, BASE).issues).not.toContain('FORWARD_HEAD')
  })

  it('기준이 없으면 절대 기준으로 판정', () => {
    expect(evaluateMetrics({ ...BASE, headForward: 0.6 }).issues).toContain('FORWARD_HEAD')
    expect(evaluateMetrics({ ...BASE, headForward: 0.3 }).issues).not.toContain('FORWARD_HEAD')
  })
})

describe('히스테리시스', () => {
  it('경고 중인 문제는 기준보다 충분히 좋아져야 풀린다', () => {
    const almost = { ...BASE, shoulderTiltDeg: 7.5 } // 기준 8° 바로 아래
    expect(evaluateMetrics(almost, BASE).issues).not.toContain('SHOULDER_TILT')
    expect(evaluateMetrics(almost, BASE, DEFAULT_THRESHOLDS, ['SHOULDER_TILT']).issues).toContain('SHOULDER_TILT')
    const better = { ...BASE, shoulderTiltDeg: 6 }
    expect(evaluateMetrics(better, BASE, DEFAULT_THRESHOLDS, ['SHOULDER_TILT']).issues).not.toContain('SHOULDER_TILT')
  })
})

describe('개인 맞춤 기준', () => {
  it('평소 어깨가 기울어진 체형이면 기준을 넓히되 기본값의 2배를 넘지 않는다', () => {
    const samples = Array.from({ length: 10 }, (_, i) => ({ ...BASE, shoulderTiltDeg: 7 + (i % 2) }))
    const t = personalizeThresholds(samples)
    expect(t.maxShoulderTiltDeg).toBeGreaterThan(DEFAULT_THRESHOLDS.maxShoulderTiltDeg)
    expect(t.maxShoulderTiltDeg).toBeLessThanOrEqual(DEFAULT_THRESHOLDS.maxShoulderTiltDeg * 2)
    expect(evaluateMetrics({ ...BASE, shoulderTiltDeg: 9 }, BASE, t).issues).not.toContain('SHOULDER_TILT')
  })

  it('바른 체형이면 기본 기준 그대로', () => {
    const samples = Array.from({ length: 10 }, () => BASE)
    expect(personalizeThresholds(samples).maxShoulderTiltDeg).toBe(DEFAULT_THRESHOLDS.maxShoulderTiltDeg)
  })
})

describe('자세 품질 점수', () => {
  it('바른 자세는 100, 나빠질수록 낮아진다', () => {
    expect(postureQuality(BASE, BASE)).toBe(100)
    const bad = postureQuality({ ...BASE, shoulderTiltDeg: 14, headForward: 0.45 }, BASE)!
    const worse = postureQuality({ ...BASE, shoulderTiltDeg: 20, headForward: 0.6, neckRatio: 0.4 }, BASE)!
    expect(bad).toBeLessThan(80)
    expect(worse).toBeLessThan(bad)
    expect(worse).toBeGreaterThanOrEqual(0)
  })

  it('측정값이 없으면 null', () => {
    expect(postureQuality(null)).toBeNull()
  })
})
