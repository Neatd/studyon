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
 *   - 좌우 양방향(절댓값) 검사
 *   - 사용자가 바른 자세로 "기준 잡기"를 하면 개인 체형에 맞춰 판정
 */

export interface PoseLandmark {
  x: number // 0~1 (화면 너비 기준)
  y: number // 0~1 (화면 높이 기준, 아래로 갈수록 커짐)
  visibility?: number
}

export type PostureStatus = 'good' | 'bad' | 'unknown'

export type PostureIssue = 'SHOULDER_TILT' | 'HEAD_SIDE' | 'HEAD_DOWN' | 'NOT_VISIBLE'

export interface PostureMetrics {
  /** 어깨 기울기 (도) */
  shoulderTiltDeg: number
  /** 코가 어깨 중심에서 좌우로 벗어난 정도 / 어깨 너비 */
  headOffsetRatio: number
  /** 어깨 중심에서 코까지의 높이 / 어깨 너비 (거북목·엎드림일수록 작아짐) */
  neckRatio: number
}

export interface PostureResult {
  status: PostureStatus
  issues: PostureIssue[]
  metrics?: PostureMetrics
}

export interface PostureThresholds {
  minVisibility: number
  maxShoulderTiltDeg: number
  maxHeadOffsetRatio: number
  /** 기준 자세가 없을 때 사용하는 절대 기준 */
  minNeckRatio: number
  /** 기준 자세 대비 neckRatio 가 이 비율 아래로 떨어지면 나쁜 자세 */
  neckDropRatio: number
}

export const DEFAULT_THRESHOLDS: PostureThresholds = {
  minVisibility: 0.5,
  maxShoulderTiltDeg: 8,
  maxHeadOffsetRatio: 0.3,
  minNeckRatio: 0.35,
  neckDropRatio: 0.8,
}

// MediaPipe Pose 랜드마크 인덱스
const NOSE = 0
const LEFT_SHOULDER = 11
const RIGHT_SHOULDER = 12

export const ISSUE_MESSAGES: Record<PostureIssue, string> = {
  SHOULDER_TILT: '어깨가 한쪽으로 기울어졌어요',
  HEAD_SIDE: '고개가 옆으로 치우쳤어요',
  HEAD_DOWN: '고개가 너무 숙여졌어요 (거북목 주의)',
  NOT_VISIBLE: '얼굴과 양쪽 어깨가 화면에 보이게 앉아주세요',
}

export function computeMetrics(landmarks: PoseLandmark[]): PostureMetrics | null {
  const nose = landmarks[NOSE]
  const left = landmarks[LEFT_SHOULDER]
  const right = landmarks[RIGHT_SHOULDER]
  if (!nose || !left || !right) return null

  const shoulderWidth = Math.hypot(left.x - right.x, left.y - right.y)
  if (shoulderWidth < 0.05) return null // 너무 멀리 있거나 옆으로 앉음

  const midX = (left.x + right.x) / 2
  const midY = (left.y + right.y) / 2
  return {
    shoulderTiltDeg: (Math.atan2(Math.abs(left.y - right.y), Math.abs(left.x - right.x)) * 180) / Math.PI,
    headOffsetRatio: Math.abs(nose.x - midX) / shoulderWidth,
    neckRatio: (midY - nose.y) / shoulderWidth,
  }
}

export function evaluatePosture(
  landmarks: PoseLandmark[] | undefined,
  baseline?: PostureMetrics | null,
  thresholds: PostureThresholds = DEFAULT_THRESHOLDS,
): PostureResult {
  if (!landmarks || landmarks.length === 0) {
    return { status: 'unknown', issues: ['NOT_VISIBLE'] }
  }
  const visible = [NOSE, LEFT_SHOULDER, RIGHT_SHOULDER].every(
    (i) => (landmarks[i]?.visibility ?? 1) >= thresholds.minVisibility,
  )
  const metrics = visible ? computeMetrics(landmarks) : null
  if (!metrics) {
    return { status: 'unknown', issues: ['NOT_VISIBLE'] }
  }

  const issues: PostureIssue[] = []
  if (metrics.shoulderTiltDeg > thresholds.maxShoulderTiltDeg) issues.push('SHOULDER_TILT')
  if (metrics.headOffsetRatio > thresholds.maxHeadOffsetRatio) issues.push('HEAD_SIDE')

  const minNeck = baseline ? baseline.neckRatio * thresholds.neckDropRatio : thresholds.minNeckRatio
  if (metrics.neckRatio < minNeck) issues.push('HEAD_DOWN')

  return { status: issues.length === 0 ? 'good' : 'bad', issues, metrics }
}
