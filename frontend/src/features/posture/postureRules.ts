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
  visibility?: number
}

export type PostureStatus = 'good' | 'bad' | 'unknown'

/** 서버에 저장하는 자세 문제 종류 (백엔드 PostureIssue enum 과 동일) */
export type PostureIssue = 'SHOULDER_TILT' | 'HEAD_TILT' | 'HEAD_SIDE' | 'HEAD_DOWN' | 'TOO_CLOSE' | 'SLOUCH'

export const POSTURE_ISSUES: PostureIssue[] = [
  'SHOULDER_TILT',
  'HEAD_TILT',
  'HEAD_SIDE',
  'HEAD_DOWN',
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
}

// MediaPipe Pose 랜드마크 인덱스
const NOSE = 0
const LEFT_EYE = 2
const RIGHT_EYE = 5
const LEFT_SHOULDER = 11
const RIGHT_SHOULDER = 12

export const ISSUE_LABELS: Record<PostureIssue, string> = {
  SHOULDER_TILT: '어깨 기울어짐',
  HEAD_TILT: '고개 기울어짐',
  HEAD_SIDE: '고개 치우침',
  HEAD_DOWN: '거북목·고개 숙임',
  TOO_CLOSE: '화면에 너무 가까움',
  SLOUCH: '구부정한 자세',
}

export const ISSUE_MESSAGES: Record<PostureIssue | 'NOT_VISIBLE', string> = {
  SHOULDER_TILT: '어깨가 한쪽으로 기울어졌어요',
  HEAD_TILT: '고개가 옆으로 기울어졌어요',
  HEAD_SIDE: '고개가 옆으로 치우쳤어요',
  HEAD_DOWN: '고개가 너무 숙여졌어요 (거북목 주의)',
  TOO_CLOSE: '화면에 너무 가까워요. 조금 뒤로 앉아주세요',
  SLOUCH: '등이 구부정해졌어요. 허리를 펴주세요',
  NOT_VISIBLE: '얼굴과 양쪽 어깨가 화면에 보이게 앉아주세요',
}

function angleDeg(ax: number, ay: number, bx: number, by: number): number {
  return (Math.atan2(Math.abs(ay - by), Math.abs(ax - bx)) * 180) / Math.PI
}

export function computeMetrics(landmarks: PoseLandmark[], minVisibility = DEFAULT_THRESHOLDS.minVisibility): PostureMetrics | null {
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
  return {
    shoulderTiltDeg: angleDeg(left.x, left.y, right.x, right.y),
    headTiltDeg: eyesVisible ? angleDeg(leftEye.x, leftEye.y, rightEye.x, rightEye.y) : 0,
    headOffsetRatio: Math.abs(nose.x - midX) / shoulderWidth,
    neckRatio: (midY - nose.y) / shoulderWidth,
    shoulderWidth,
    shoulderY: midY,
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
  }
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
  return {
    shoulderTiltDeg: sum.shoulderTiltDeg / n,
    headTiltDeg: sum.headTiltDeg / n,
    headOffsetRatio: sum.headOffsetRatio / n,
    neckRatio: sum.neckRatio / n,
    shoulderWidth: sum.shoulderWidth / n,
    shoulderY: sum.shoulderY / n,
  }
}

/** 측정값(metrics)만으로 판정 — 기준 자세(baseline)가 있으면 개인 기준, 없으면 절대 기준 */
export function evaluateMetrics(
  metrics: PostureMetrics | null,
  baseline?: PostureMetrics | null,
  thresholds: PostureThresholds = DEFAULT_THRESHOLDS,
): PostureResult {
  if (!metrics) return { status: 'unknown', issues: [] }

  const issues: PostureIssue[] = []
  if (metrics.shoulderTiltDeg > thresholds.maxShoulderTiltDeg) issues.push('SHOULDER_TILT')
  if (metrics.headTiltDeg > thresholds.maxHeadTiltDeg) issues.push('HEAD_TILT')
  if (metrics.headOffsetRatio > thresholds.maxHeadOffsetRatio) issues.push('HEAD_SIDE')

  const minNeck = baseline ? baseline.neckRatio * thresholds.neckDropRatio : thresholds.minNeckRatio
  if (metrics.neckRatio < minNeck) issues.push('HEAD_DOWN')

  const maxWidth = baseline ? baseline.shoulderWidth * thresholds.closerRatio : thresholds.maxShoulderWidth
  if (metrics.shoulderWidth > maxWidth) issues.push('TOO_CLOSE')

  // 구부정함은 사람/카메라마다 기준 위치가 달라서 기준 자세가 있을 때만 판정한다
  if (baseline && metrics.shoulderY - baseline.shoulderY > thresholds.slouchDrop) issues.push('SLOUCH')

  return { status: issues.length === 0 ? 'good' : 'bad', issues, metrics }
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
