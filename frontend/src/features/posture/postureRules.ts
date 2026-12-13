/**
 * 자세 판정 규칙 (순수 함수 → 단위 테스트 가능)
 *
 * 기존 팀 프로젝트의 OpenPose 알고리즘:
 *   "목(Neck)과 가슴(Chest)의 x좌표 차이가 20px 이상이면 기울어진 자세"
 *   - 서버(Flask)로 0.5초마다 웹캠 이미지를 업로드해서 판정 → 개인정보/트래픽/서버 비용 문제
 *   - 한쪽 방향(neck.x - chest.x >= 20)만 검사하는 버그, 해상도에 따라 20px 의 의미가 달라지는 문제
 *
 * 개선:
 *   - MediaPipe Pose 로 브라우저에서 바로 추론 (영상이 기기 밖으로 나가지 않음)
 *   - 픽셀 대신 "어깨 너비 대비 비율"을 사용 → 카메라 거리/해상도와 무관
 *   - 6가지 자세 문제를 구분해서 판정, 좌우 양방향(절댓값) 검사
 *   - 사용자가 바른 자세로 "기준 잡기"를 하면 개인 체형/카메라 위치에 맞춰 판정
 *   - 프레임마다 흔들리는 값을 지수이동평균(EMA)으로 부드럽게 만들어 오탐 감소
 */

export interface PoseLandmark {
  x: number // 0~1 (화면 너비 기준)
  y: number // 0~1 (화면 높이 기준, 아래로 갈수록 커짐)
  /** 깊이. 월드 랜드마크는 미터 단위(엉덩이 중심 원점), 작을수록 카메라에 가깝다 */
  z?: number
  visibility?: number
}

export type PostureStatus = 'good' | 'bad' | 'unknown'

/** 서버에 저장하는 자세 문제 종류 (백엔드 PostureIssue enum 과 동일) */
export type PostureIssue = 'SHOULDER_TILT' | 'HEAD_TILT' | 'HEAD_SIDE' | 'HEAD_DOWN' | 'FORWARD_HEAD' | 'TOO_CLOSE' | 'SLOUCH'

export const POSTURE_ISSUES: PostureIssue[] = [
  'SHOULDER_TILT',
  'HEAD_TILT',
  'HEAD_SIDE',
  'HEAD_DOWN',
  'FORWARD_HEAD',
  'TOO_CLOSE',
  'SLOUCH',
]

export interface PostureMetrics {
  /** 어깨 기울기 (도) */
  shoulderTiltDeg: number
  /** 두 눈을 이은 선의 기울기 (도) — 고개를 갸웃한 정도 */
  headTiltDeg: number
  /** 코가 어깨 중심에서 좌우로 벗어난 정도 / 어깨 너비 */
  headOffsetRatio: number
  /** 어깨 중심에서 코까지의 높이 / 어깨 너비 (거북목·고개 숙임일수록 작아짐) */
  neckRatio: number
  /** 화면 너비 대비 어깨 너비 (화면에 가까이 갈수록 커짐) */
  shoulderWidth: number
  /** 어깨 중심의 세로 위치 (구부정하게 내려앉을수록 커짐) */
  shoulderY: number
  /**
   * (3D) 귀가 어깨보다 카메라 쪽으로 나온 정도 / 어깨 너비. 클수록 머리가 앞으로 나온 거북목.
   * 정면 카메라의 2D 좌표로는 "숙임"과 "앞으로 내밂"을 구분하기 어려워 깊이(z)를 쓴다. 깊이를 못 얻으면 null
   */
  headForward?: number | null
  /** 화면과의 대략적인 거리(cm). 실제 어깨 너비(월드 좌표)와 화면 속 어깨 너비로 추정, 못 구하면 null */
  distanceCm?: number | null
}

export interface PostureResult {
  status: PostureStatus
  issues: PostureIssue[]
  metrics?: PostureMetrics
}

export interface PostureThresholds {
  minVisibility: number
  maxShoulderTiltDeg: number
  maxHeadTiltDeg: number
  maxHeadOffsetRatio: number
  /** 기준 자세가 없을 때 사용하는 절대 기준 */
  minNeckRatio: number
  maxShoulderWidth: number
  /** 기준 자세 대비 neckRatio 가 이 비율 아래로 떨어지면 고개 숙임 */
  neckDropRatio: number
  /** 기준 자세 대비 어깨 너비가 이 배수 이상이면 화면에 너무 가까움 */
  closerRatio: number
  /** 기준 자세 대비 어깨가 화면 높이의 이 비율 이상 내려가면 구부정함 */
  slouchDrop: number
  /** 기준 자세 대비 머리가 어깨 너비의 이 비율 이상 앞으로 나오면 거북목 (기준이 없으면 headForward 절대값 기준) */
  forwardHeadDelta: number
  maxHeadForward: number
  /** 기준 자세가 없을 때: 화면과 이 거리(cm)보다 가까우면 너무 가까움 */
  minDistanceCm: number
  /** 이미 경고 중인 문제는 기준의 이 비율만큼 좋아져야 풀린다 (경계에서 깜빡임 방지) */
  hysteresis: number
}

export const DEFAULT_THRESHOLDS: PostureThresholds = {
  minVisibility: 0.5,
  maxShoulderTiltDeg: 8,
  maxHeadTiltDeg: 12,
  maxHeadOffsetRatio: 0.3,
  minNeckRatio: 0.35,
  maxShoulderWidth: 0.75,
  neckDropRatio: 0.8,
  closerRatio: 1.25,
  slouchDrop: 0.07,
  forwardHeadDelta: 0.18,
  maxHeadForward: 0.55,
  minDistanceCm: 40,
  hysteresis: 0.85,
}

// MediaPipe Pose 랜드마크 인덱스
const NOSE = 0
const LEFT_EYE = 2
const RIGHT_EYE = 5
const LEFT_EAR = 7
const RIGHT_EAR = 8
const LEFT_SHOULDER = 11
const RIGHT_SHOULDER = 12

/** 일반 노트북 웹캠의 가로 화각(도). 거리 추정에만 쓰므로 정확할 필요는 없다 */
export const WEBCAM_HFOV_DEG = 65

export const ISSUE_LABELS: Record<PostureIssue, string> = {
  SHOULDER_TILT: '어깨 기울어짐',
  HEAD_TILT: '고개 기울어짐',
  HEAD_SIDE: '고개 치우침',
  HEAD_DOWN: '거북목·고개 숙임',
  FORWARD_HEAD: '머리 앞으로 내밂',
  TOO_CLOSE: '화면에 너무 가까움',
  SLOUCH: '구부정한 자세',
}

export const ISSUE_MESSAGES: Record<PostureIssue | 'NOT_VISIBLE', string> = {
  SHOULDER_TILT: '어깨가 한쪽으로 기울어졌어요',
  HEAD_TILT: '고개가 옆으로 기울어졌어요',
  HEAD_SIDE: '고개가 옆으로 치우쳤어요',
  HEAD_DOWN: '고개가 너무 숙여졌어요 (거북목 주의)',
  FORWARD_HEAD: '머리가 화면 쪽으로 나왔어요. 턱을 당기고 귀를 어깨 위로',
  TOO_CLOSE: '화면에 너무 가까워요. 조금 뒤로 앉아주세요',
  SLOUCH: '등이 구부정해졌어요. 허리를 펴주세요',
  NOT_VISIBLE: '얼굴과 양쪽 어깨가 화면에 보이게 앉아주세요',
}

function angleDeg(ax: number, ay: number, bx: number, by: number): number {
  return (Math.atan2(Math.abs(ay - by), Math.abs(ax - bx)) * 180) / Math.PI
}

/** 월드 랜드마크로 머리 앞쪽 내밂 정도와 화면 거리를 구한다 (둘 다 실패하면 null) */
export function computeDepthMetrics(
  world: PoseLandmark[] | null | undefined,
  imageShoulderWidthX: number,
  hfovDeg = WEBCAM_HFOV_DEG,
): { headForward: number | null; distanceCm: number | null } {
  if (!world) return { headForward: null, distanceCm: null }
  const ls = world[LEFT_SHOULDER]
  const rs = world[RIGHT_SHOULDER]
  const le = world[LEFT_EAR]
  const re = world[RIGHT_EAR]
  if (!ls || !rs || ls.z === undefined || rs.z === undefined) return { headForward: null, distanceCm: null }
  const realWidth = Math.hypot(ls.x - rs.x, ls.y - rs.y, ls.z - rs.z) // 미터
  if (realWidth < 0.15 || realWidth > 0.7) return { headForward: null, distanceCm: null }

  let headForward: number | null = null
  if (le && re && le.z !== undefined && re.z !== undefined) {
    const shoulderZ = (ls.z + rs.z) / 2
    const earZ = (le.z + re.z) / 2
    headForward = (shoulderZ - earZ) / realWidth // 귀가 어깨보다 카메라에 가까울수록 커진다
  }

  let distanceCm: number | null = null
  if (imageShoulderWidthX > 0.02) {
    const meters = realWidth / (2 * Math.tan(((hfovDeg / 2) * Math.PI) / 180) * imageShoulderWidthX)
    distanceCm = Math.round(Math.min(200, Math.max(15, meters * 100)))
  }
  return { headForward, distanceCm }
}

export function computeMetrics(
  landmarks: PoseLandmark[],
  minVisibility = DEFAULT_THRESHOLDS.minVisibility,
  world?: PoseLandmark[] | null,
): PostureMetrics | null {
  const nose = landmarks[NOSE]
  const leftEye = landmarks[LEFT_EYE]
  const rightEye = landmarks[RIGHT_EYE]
  const left = landmarks[LEFT_SHOULDER]
  const right = landmarks[RIGHT_SHOULDER]
  if (!nose || !left || !right) return null
  const visible = [nose, left, right].every((p) => (p.visibility ?? 1) >= minVisibility)
  if (!visible) return null

  const shoulderWidth = Math.hypot(left.x - right.x, left.y - right.y)
  if (shoulderWidth < 0.05) return null // 너무 멀리 있거나 옆으로 앉음

  const midX = (left.x + right.x) / 2
  const midY = (left.y + right.y) / 2
  const eyesVisible = leftEye && rightEye && [leftEye, rightEye].every((p) => (p.visibility ?? 1) >= minVisibility)
  const depth = computeDepthMetrics(world, Math.abs(left.x - right.x))
  return {
    shoulderTiltDeg: angleDeg(left.x, left.y, right.x, right.y),
    headTiltDeg: eyesVisible ? angleDeg(leftEye.x, leftEye.y, rightEye.x, rightEye.y) : 0,
    headOffsetRatio: Math.abs(nose.x - midX) / shoulderWidth,
    neckRatio: (midY - nose.y) / shoulderWidth,
    shoulderWidth,
    shoulderY: midY,
    headForward: depth.headForward,
    distanceCm: depth.distanceCm,
  }
}

/** 지수이동평균: 이전 값에 새 값을 alpha 만큼 섞는다 (alpha 가 작을수록 부드럽지만 반응이 느림) */
export function smoothMetrics(prev: PostureMetrics | null, next: PostureMetrics, alpha = 0.35): PostureMetrics {
  if (!prev) return next
  const mix = (a: number, b: number) => a + (b - a) * alpha
  return {
    shoulderTiltDeg: mix(prev.shoulderTiltDeg, next.shoulderTiltDeg),
    headTiltDeg: mix(prev.headTiltDeg, next.headTiltDeg),
    headOffsetRatio: mix(prev.headOffsetRatio, next.headOffsetRatio),
    neckRatio: mix(prev.neckRatio, next.neckRatio),
    shoulderWidth: mix(prev.shoulderWidth, next.shoulderWidth),
    shoulderY: mix(prev.shoulderY, next.shoulderY),
    headForward: mixOptional(prev.headForward, next.headForward, alpha),
    distanceCm: next.distanceCm == null ? null : Math.round(mixOptional(prev.distanceCm, next.distanceCm, alpha) ?? next.distanceCm),
  }
}

function mixOptional(a: number | null | undefined, b: number | null | undefined, alpha: number): number | null {
  if (b == null) return null
  if (a == null) return b
  return a + (b - a) * alpha
}

function meanOf(values: (number | null | undefined)[]): number | null {
  const v = values.filter((x): x is number => typeof x === 'number')
  return v.length === 0 ? null : v.reduce((s, x) => s + x, 0) / v.length
}

/** 기준 자세 보정: 여러 프레임의 평균을 기준으로 삼아 순간적인 흔들림의 영향을 줄인다 */
export function averageMetrics(samples: PostureMetrics[]): PostureMetrics | null {
  if (samples.length === 0) return null
  const sum = samples.reduce(
    (acc, m) => ({
      shoulderTiltDeg: acc.shoulderTiltDeg + m.shoulderTiltDeg,
      headTiltDeg: acc.headTiltDeg + m.headTiltDeg,
      headOffsetRatio: acc.headOffsetRatio + m.headOffsetRatio,
      neckRatio: acc.neckRatio + m.neckRatio,
      shoulderWidth: acc.shoulderWidth + m.shoulderWidth,
      shoulderY: acc.shoulderY + m.shoulderY,
    }),
    { shoulderTiltDeg: 0, headTiltDeg: 0, headOffsetRatio: 0, neckRatio: 0, shoulderWidth: 0, shoulderY: 0 },
  )
  const n = samples.length
  const distance = meanOf(samples.map((m) => m.distanceCm))
  return {
    shoulderTiltDeg: sum.shoulderTiltDeg / n,
    headTiltDeg: sum.headTiltDeg / n,
    headOffsetRatio: sum.headOffsetRatio / n,
    neckRatio: sum.neckRatio / n,
    shoulderWidth: sum.shoulderWidth / n,
    shoulderY: sum.shoulderY / n,
    headForward: meanOf(samples.map((m) => m.headForward)),
    distanceCm: distance === null ? null : Math.round(distance),
  }
}

function stdOf(values: number[]): number {
  if (values.length < 2) return 0
  const mean = values.reduce((s, x) => s + x, 0) / values.length
  return Math.sqrt(values.reduce((s, x) => s + (x - mean) ** 2, 0) / (values.length - 1))
}

/**
 * 개인 맞춤 기준: 기준 잡기 동안의 흔들림(표준편차)과 평소 자세를 반영해 기준을 조정한다.
 * - 원래 어깨가 약간 기울어진 체형이면 그만큼 기준을 넓혀 "항상 경고"를 막는다 (평균 + 3σ + 여유)
 * - 반대로 기준을 너무 넓히지는 않는다 (기본값의 2배까지)
 */
export function personalizeThresholds(
  samples: PostureMetrics[],
  base: PostureThresholds = DEFAULT_THRESHOLDS,
): PostureThresholds {
  if (samples.length < 5) return base
  const widen = (values: number[], fallback: number, margin: number) => {
    const mean = values.reduce((s, x) => s + x, 0) / values.length
    const limit = mean + 3 * stdOf(values) + margin
    return Math.min(fallback * 2, Math.max(fallback, limit))
  }
  return {
    ...base,
    maxShoulderTiltDeg: widen(samples.map((m) => m.shoulderTiltDeg), base.maxShoulderTiltDeg, 3),
    maxHeadTiltDeg: widen(samples.map((m) => m.headTiltDeg), base.maxHeadTiltDeg, 4),
    maxHeadOffsetRatio: widen(samples.map((m) => m.headOffsetRatio), base.maxHeadOffsetRatio, 0.1),
  }
}

/**
 * 측정값(metrics)만으로 판정 — 기준 자세(baseline)가 있으면 개인 기준, 없으면 절대 기준.
 * active: 직전에 경고 중이던 문제. 이 문제들은 기준보다 확실히 좋아져야(hysteresis) 풀린다 → 경계에서 깜빡이지 않음
 */
export function evaluateMetrics(
  metrics: PostureMetrics | null,
  baseline?: PostureMetrics | null,
  thresholds: PostureThresholds = DEFAULT_THRESHOLDS,
  active: readonly PostureIssue[] = [],
): PostureResult {
  if (!metrics) return { status: 'unknown', issues: [] }

  const h = thresholds.hysteresis
  /** value 가 limit 보다 크면 문제 (이미 문제였으면 limit*h 보다 커도 계속 문제) */
  const over = (issue: PostureIssue, value: number, limit: number) => value > (active.includes(issue) ? limit * h : limit)
  /** value 가 limit 보다 작으면 문제 */
  const under = (issue: PostureIssue, value: number, limit: number) => value < (active.includes(issue) ? limit / h : limit)

  const issues: PostureIssue[] = []
  if (over('SHOULDER_TILT', metrics.shoulderTiltDeg, thresholds.maxShoulderTiltDeg)) issues.push('SHOULDER_TILT')
  if (over('HEAD_TILT', metrics.headTiltDeg, thresholds.maxHeadTiltDeg)) issues.push('HEAD_TILT')
  if (over('HEAD_SIDE', metrics.headOffsetRatio, thresholds.maxHeadOffsetRatio)) issues.push('HEAD_SIDE')

  const minNeck = baseline ? baseline.neckRatio * thresholds.neckDropRatio : thresholds.minNeckRatio
  if (under('HEAD_DOWN', metrics.neckRatio, minNeck)) issues.push('HEAD_DOWN')

  // 머리 앞으로 내밂(3D): 기준 자세의 깊이가 있으면 그 대비, 없으면 절대 기준
  if (metrics.headForward != null) {
    const limit = baseline?.headForward != null ? baseline.headForward + thresholds.forwardHeadDelta : thresholds.maxHeadForward
    if (over('FORWARD_HEAD', metrics.headForward, limit)) issues.push('FORWARD_HEAD')
  }

  const maxWidth = baseline ? baseline.shoulderWidth * thresholds.closerRatio : thresholds.maxShoulderWidth
  const tooCloseByWidth = over('TOO_CLOSE', metrics.shoulderWidth, maxWidth)
  const tooCloseByDistance = !baseline && metrics.distanceCm != null && under('TOO_CLOSE', metrics.distanceCm, thresholds.minDistanceCm)
  if (tooCloseByWidth || tooCloseByDistance) issues.push('TOO_CLOSE')

  // 구부정함은 사람/카메라마다 기준 위치가 달라서 기준 자세가 있을 때만 판정한다
  if (baseline && over('SLOUCH', metrics.shoulderY - baseline.shoulderY, thresholds.slouchDrop)) issues.push('SLOUCH')

  return { status: issues.length === 0 ? 'good' : 'bad', issues, metrics }
}

/**
 * 순간 자세 품질 0~100: 기준을 얼마나 넘었는지를 연속값으로 (경고는 '넘었다/안 넘었다'지만 품질은 얼마나 나쁜지까지).
 * 각 항목이 기준을 넘은 비율만큼 깎고, 항목당 최대 35점까지만 깎는다.
 */
export function postureQuality(
  metrics: PostureMetrics | null,
  baseline?: PostureMetrics | null,
  thresholds: PostureThresholds = DEFAULT_THRESHOLDS,
): number | null {
  if (!metrics) return null
  const penalty = (value: number, limit: number) => (value <= limit * 0.7 ? 0 : Math.min(35, ((value - limit * 0.7) / limit) * 60))
  let score = 100
  score -= penalty(metrics.shoulderTiltDeg, thresholds.maxShoulderTiltDeg)
  score -= penalty(metrics.headTiltDeg, thresholds.maxHeadTiltDeg)
  score -= penalty(metrics.headOffsetRatio, thresholds.maxHeadOffsetRatio)
  // 목 높이는 "기준보다 몇 % 낮아졌나"로 (기준이 없으면 절대 기준에서 역산한 평소 값 대비)
  const usualNeck = baseline ? baseline.neckRatio : thresholds.minNeckRatio / thresholds.neckDropRatio
  if (usualNeck > 0) score -= penalty(Math.max(0, (usualNeck - metrics.neckRatio) / usualNeck), 1 - thresholds.neckDropRatio)
  if (metrics.headForward != null) {
    const base = baseline?.headForward ?? thresholds.maxHeadForward - thresholds.forwardHeadDelta
    score -= penalty(Math.max(0, metrics.headForward - base), thresholds.forwardHeadDelta)
  }
  if (baseline) score -= penalty(Math.max(0, metrics.shoulderY - baseline.shoulderY), thresholds.slouchDrop)
  return Math.max(0, Math.round(score))
}

/** 랜드마크에서 바로 판정 (흔들림 보정 없이 한 프레임 기준) */
export function evaluatePosture(
  landmarks: PoseLandmark[] | undefined,
  baseline?: PostureMetrics | null,
  thresholds: PostureThresholds = DEFAULT_THRESHOLDS,
): PostureResult {
  if (!landmarks || landmarks.length === 0) return { status: 'unknown', issues: [] }
  return evaluateMetrics(computeMetrics(landmarks, thresholds.minVisibility), baseline, thresholds)
}

/** 세션 자세 점수: 자세를 판정할 수 있었던 시간 중 바른 자세였던 시간의 비율 (0~100) */
export function postureScore(goodMs: number, measuredMs: number): number | null {
  if (measuredMs < 5_000) return null // 5초 미만이면 점수를 매기지 않음
  return Math.round((goodMs / measuredMs) * 100)
}
