import type { PoseLandmarker } from '@mediapipe/tasks-vision'
import { useCallback, useEffect, useRef, useState, type RefObject } from 'react'
import {
  averageMetrics,
  computeMetrics,
  evaluateMetrics,
  postureScore,
  smoothMetrics,
  type PoseLandmark,
  type PostureIssue,
  type PostureMetrics,
  type PostureResult,
} from './postureRules'

// 설치된 @mediapipe/tasks-vision 버전과 맞춘다 (package.json 참고)
const WASM_URL = 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@1.3.0/wasm'

/** lite: 가볍고 빠름(약 5MB) / full: 더 정확하지만 무거움(약 10MB) */
export type PoseModel = 'lite' | 'full'
const MODEL_URLS: Record<PoseModel, string> = {
  lite: 'https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task',
  full: 'https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_full/float16/1/pose_landmarker_full.task',
}

/** 나쁜 자세가 이 시간 이상 계속되면 경고 1회 */
const WARNING_AFTER_MS = 3000
const DETECT_INTERVAL_MS = 300
const CALIBRATION_MS = 4000
const BASELINE_STORAGE_KEY = 'studyon.posture.baseline'

const landmarkerCache = new Map<PoseModel, Promise<PoseLandmarker>>()

/** 모델은 수 MB 라서 앱 전체에서 한 번만 로드하고 재사용한다 (동적 import 로 첫 화면 번들에서도 제외) */
function loadLandmarker(model: PoseModel): Promise<PoseLandmarker> {
  let promise = landmarkerCache.get(model)
  if (!promise) {
    promise = import('@mediapipe/tasks-vision')
      .then(async ({ FilesetResolver, PoseLandmarker }) => {
        const vision = await FilesetResolver.forVisionTasks(WASM_URL)
        return PoseLandmarker.createFromOptions(vision, {
          baseOptions: { modelAssetPath: MODEL_URLS[model], delegate: 'GPU' },
          runningMode: 'VIDEO',
          numPoses: 1,
        })
      })
      .catch((e: unknown) => {
        landmarkerCache.delete(model)
        throw e
      })
    landmarkerCache.set(model, promise)
  }
  return promise
}

function loadBaseline(): PostureMetrics | null {
  try {
    const raw = localStorage.getItem(BASELINE_STORAGE_KEY)
    return raw ? (JSON.parse(raw) as PostureMetrics) : null
  } catch {
    return null
  }
}

function saveBaseline(baseline: PostureMetrics | null) {
  try {
    if (baseline) localStorage.setItem(BASELINE_STORAGE_KEY, JSON.stringify(baseline))
    else localStorage.removeItem(BASELINE_STORAGE_KEY)
  } catch {
    // 저장소를 쓸 수 없는 환경이면 이번 세션에서만 사용
  }
}

/** 세션 동안 쌓이는 자세 통계 → 학습 기록과 함께 서버에 저장 */
export interface PostureSessionStats {
  warnings: number
  score: number | null
  issueCounts: Partial<Record<PostureIssue, number>>
}

interface Options {
  enabled: boolean
  model?: PoseModel
  onWarning?: (issues: PostureIssue[]) => void
}

export function usePostureDetector(
  videoRef: RefObject<HTMLVideoElement | null>,
  { enabled, model = 'lite', onWarning }: Options,
) {
  // 마지막으로 로드가 끝난 모델 (모델을 바꾸면 새 모델이 로드될 때까지 준비 중으로 표시)
  const [loadedModel, setLoadedModel] = useState<PoseModel | null>(null)
  const modelReady = loadedModel === model
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<PostureResult>({ status: 'unknown', issues: [] })
  const [landmarks, setLandmarks] = useState<PoseLandmark[] | null>(null)
  const [warnings, setWarnings] = useState(0)
  const [baseline, setBaseline] = useState<PostureMetrics | null>(loadBaseline)
  const [calibrating, setCalibrating] = useState(false)

  const smoothedRef = useRef<PostureMetrics | null>(null)
  const badSinceRef = useRef<number | null>(null)
  const warnedRef = useRef(false)
  const lastTickRef = useRef<number | null>(null)
  const statsRef = useRef({ measuredMs: 0, goodMs: 0, issueCounts: {} as Partial<Record<PostureIssue, number>> })
  const calibrationRef = useRef<{ until: number; samples: PostureMetrics[] } | null>(null)
  const onWarningRef = useRef(onWarning)
  useEffect(() => {
    onWarningRef.current = onWarning
  }, [onWarning])

  useEffect(() => {
    if (!enabled) {
      lastTickRef.current = null
      return
    }
    let cancelled = false
    let timer: number | undefined

    loadLandmarker(model)
      .then((landmarker) => {
        if (cancelled) return
        setLoadedModel(model)
        setError(null)
        timer = window.setInterval(() => {
          const video = videoRef.current
          if (!video || video.readyState < 2) return

          const now = Date.now()
          const elapsed = lastTickRef.current ? Math.min(now - lastTickRef.current, 2000) : 0
          lastTickRef.current = now

          const detection = landmarker.detectForVideo(video, performance.now())
          const points = detection.landmarks[0] ?? null
          setLandmarks(points)

          const raw = points ? computeMetrics(points) : null
          smoothedRef.current = raw ? smoothMetrics(smoothedRef.current, raw) : null

          // 기준 자세 보정 중이면 샘플을 모으고, 시간이 지나면 평균으로 확정
          const calibration = calibrationRef.current
          if (calibration) {
            if (raw) calibration.samples.push(raw)
            if (now >= calibration.until) {
              const avg = averageMetrics(calibration.samples)
              calibrationRef.current = null
              setCalibrating(false)
              if (avg) {
                setBaseline(avg)
                saveBaseline(avg)
              }
            }
            return
          }

          const next = evaluateMetrics(smoothedRef.current, baseline)
          setResult(next)

          // 자세 점수용 시간 집계 (판정 가능했던 시간 중 바른 자세였던 시간)
          if (next.status !== 'unknown') {
            statsRef.current.measuredMs += elapsed
            if (next.status === 'good') statsRef.current.goodMs += elapsed
          }

          // 나쁜 자세가 WARNING_AFTER_MS 이상 지속되면 경고 1회 (같은 구간에서 중복 카운트하지 않음)
          if (next.status === 'bad') {
            badSinceRef.current ??= now
            if (!warnedRef.current && now - badSinceRef.current >= WARNING_AFTER_MS) {
              warnedRef.current = true
              setWarnings((w) => w + 1)
              for (const issue of next.issues) {
                statsRef.current.issueCounts[issue] = (statsRef.current.issueCounts[issue] ?? 0) + 1
              }
              onWarningRef.current?.(next.issues)
            }
          } else if (next.status === 'good') {
            badSinceRef.current = null
            warnedRef.current = false
          }
        }, DETECT_INTERVAL_MS)
      })
      .catch(() => {
        if (!cancelled) setError('자세 인식 모델을 불러오지 못했습니다. 네트워크를 확인해주세요.')
      })

    return () => {
      cancelled = true
      window.clearInterval(timer)
    }
  }, [enabled, baseline, videoRef, model])

  /** 바른 자세로 앉은 상태에서 4초 동안 측정한 평균을 기준 자세로 저장 */
  const calibrate = useCallback(() => {
    calibrationRef.current = { until: Date.now() + CALIBRATION_MS, samples: [] }
    setCalibrating(true)
  }, [])

  const clearCalibration = useCallback(() => {
    setBaseline(null)
    saveBaseline(null)
  }, [])

  /** 세션 종료: 통계를 돌려주고 초기화 */
  const takeSessionStats = useCallback((): PostureSessionStats => {
    const s = statsRef.current
    const stats: PostureSessionStats = {
      warnings,
      score: postureScore(s.goodMs, s.measuredMs),
      issueCounts: { ...s.issueCounts },
    }
    statsRef.current = { measuredMs: 0, goodMs: 0, issueCounts: {} }
    badSinceRef.current = null
    warnedRef.current = false
    setWarnings(0)
    return stats
  }, [warnings])

  return {
    modelReady,
    error,
    result,
    landmarks,
    warnings,
    calibrated: baseline !== null,
    calibrating,
    calibrate,
    clearCalibration,
    takeSessionStats,
  }
}
