import type { PoseLandmarker } from '@mediapipe/tasks-vision'
import { useCallback, useEffect, useRef, useState, type RefObject } from 'react'
import {
  averageMetrics,
  computeMetrics,
  DEFAULT_THRESHOLDS,
  evaluateMetrics,
  personalizeThresholds,
  postureQuality,
  postureScore,
  smoothMetrics,
  type PoseLandmark,
  type PostureIssue,
  type PostureMetrics,
  type PostureResult,
  type PostureThresholds,
} from './postureRules'

// 설치된 @mediapipe/tasks-vision 버전과 같은 WASM (vite.config.ts 가 빌드 때 버전을 넣는다)
const WASM_URL = `https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@${__MEDIAPIPE_VERSION__}/wasm`

/** lite: 가볍고 빠름(약 5MB) / full: 더 정확하지만 무거움(약 10MB) */
export type PoseModel = 'lite' | 'full'
/** auto: 성능이 되는 기기는 full 로 시작하고, 추론이 느리면 lite 로 자동 전환 */
export type PoseModelChoice = PoseModel | 'auto'
/** auto 모드에서 추론 시간 중앙값이 이보다 길면 lite 로 내린다 (300ms 마다 추론하므로 여유 있게) */
const AUTO_DOWNGRADE_MS = 60
const AUTO_SAMPLE_COUNT = 20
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

/** 기준 자세 + 그때 잰 흔들림으로 맞춘 개인 기준 */
interface BaselineProfile {
  metrics: PostureMetrics
  thresholds: PostureThresholds
}

function loadBaseline(): BaselineProfile | null {
  try {
    const raw = localStorage.getItem(BASELINE_STORAGE_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as BaselineProfile | PostureMetrics
    // 예전 버전은 측정값만 저장했다 → 기본 기준과 함께 쓴다
    if ('metrics' in parsed) return { metrics: parsed.metrics, thresholds: { ...DEFAULT_THRESHOLDS, ...parsed.thresholds } }
    return { metrics: parsed, thresholds: DEFAULT_THRESHOLDS }
  } catch {
    return null
  }
}

function saveBaseline(profile: BaselineProfile | null) {
  try {
    if (profile) localStorage.setItem(BASELINE_STORAGE_KEY, JSON.stringify(profile))
    else localStorage.removeItem(BASELINE_STORAGE_KEY)
  } catch {
    // 저장소를 쓸 수 없는 환경이면 이번 세션에서만 사용
  }
}

function median(values: number[]): number {
  const sorted = [...values].sort((a, b) => a - b)
  return sorted[Math.floor(sorted.length / 2)] ?? 0
}

function initialModel(choice: PoseModelChoice): PoseModel {
  if (choice !== 'auto') return choice
  // 코어가 넉넉한 기기는 정확한 모델로 시작 (느리면 아래에서 자동으로 내림)
  return (navigator.hardwareConcurrency ?? 4) >= 8 ? 'full' : 'lite'
}

/** 세션 동안 쌓이는 자세 통계 → 학습 기록과 함께 서버에 저장 */
export interface PostureSessionStats {
  warnings: number
  score: number | null
  issueCounts: Partial<Record<PostureIssue, number>>
}

interface Options {
  enabled: boolean
  model?: PoseModelChoice
  onWarning?: (issues: PostureIssue[]) => void
}

export function usePostureDetector(
  videoRef: RefObject<HTMLVideoElement | null>,
  { enabled, model: choice = 'auto', onWarning }: Options,
) {
  // auto 일 때 실제로 쓰는 모델 (추론이 느리면 lite 로 내려간다)
  const [downgraded, setDowngraded] = useState(false)
  const model: PoseModel = choice === 'auto' ? (downgraded ? 'lite' : initialModel('auto')) : choice
  // 마지막으로 로드가 끝난 모델 (모델을 바꾸면 새 모델이 로드될 때까지 준비 중으로 표시)
  const [loadedModel, setLoadedModel] = useState<PoseModel | null>(null)
  const modelReady = loadedModel === model
  const [inferenceMs, setInferenceMs] = useState<number | null>(null)
  const [quality, setQuality] = useState<number | null>(null)
  /** 분 단위 평균 자세 품질 (세션 그래프) */
  const [timeline, setTimeline] = useState<number[]>([])
  const minuteRef = useRef<{ start: number; sum: number; n: number } | null>(null)
  const inferenceSamplesRef = useRef<number[]>([])
  const activeIssuesRef = useRef<PostureIssue[]>([])
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<PostureResult>({ status: 'unknown', issues: [] })
  const [landmarks, setLandmarks] = useState<PoseLandmark[] | null>(null)
  const [warnings, setWarnings] = useState(0)
  const [profile, setProfile] = useState<BaselineProfile | null>(loadBaseline)
  const baseline = profile?.metrics ?? null
  const thresholds = profile?.thresholds ?? DEFAULT_THRESHOLDS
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

          const started = performance.now()
          const detection = landmarker.detectForVideo(video, started)
          const took = performance.now() - started
          const samples = inferenceSamplesRef.current
          samples.push(took)
          if (samples.length > AUTO_SAMPLE_COUNT) samples.shift()
          if (samples.length === AUTO_SAMPLE_COUNT) setInferenceMs(Math.round(median(samples)))
          // auto: 이 기기에서 full 모델이 버거우면 lite 로 (한 번만)
          if (choice === 'auto' && model === 'full' && samples.length === AUTO_SAMPLE_COUNT && median(samples) > AUTO_DOWNGRADE_MS) {
            inferenceSamplesRef.current = []
            setDowngraded(true)
            return
          }

          const points = detection.landmarks[0] ?? null
          const world = detection.worldLandmarks?.[0] ?? null
          setLandmarks(points)

          const raw = points ? computeMetrics(points, thresholds.minVisibility, world) : null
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
                // 기준 자세와 함께, 그동안의 흔들림으로 개인 기준을 맞춘다
                const next = { metrics: avg, thresholds: personalizeThresholds(calibration.samples) }
                setProfile(next)
                saveBaseline(next)
              }
            }
            return
          }

          const next = evaluateMetrics(smoothedRef.current, baseline, thresholds, activeIssuesRef.current)
          activeIssuesRef.current = next.issues
          setResult(next)

          // 자세 품질(0~100)과 분 단위 그래프
          const q = postureQuality(smoothedRef.current, baseline, thresholds)
          setQuality(q)
          if (q !== null) {
            const minute = minuteRef.current ?? { start: now, sum: 0, n: 0 }
            minute.sum += q
            minute.n += 1
            if (now - minute.start >= 60_000) {
              const avgQ = Math.round(minute.sum / minute.n)
              setTimeline((t) => [...t.slice(-119), avgQ])
              minuteRef.current = { start: now, sum: 0, n: 0 }
            } else {
              minuteRef.current = minute
            }
          }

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
  }, [enabled, baseline, thresholds, videoRef, model, choice])

  /** 바른 자세로 앉은 상태에서 4초 동안 측정한 평균을 기준 자세로 저장 */
  const calibrate = useCallback(() => {
    calibrationRef.current = { until: Date.now() + CALIBRATION_MS, samples: [] }
    setCalibrating(true)
  }, [])

  const clearCalibration = useCallback(() => {
    setProfile(null)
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
    activeIssuesRef.current = []
    minuteRef.current = null
    setWarnings(0)
    setTimeline([])
    return stats
  }, [warnings])

  return {
    modelReady,
    /** 실제로 쓰고 있는 모델 (auto 면 기기 성능에 따라 정해짐) */
    activeModel: model,
    inferenceMs,
    /** 지금 자세 품질 0~100 */
    quality,
    /** 분 단위 평균 자세 품질 */
    timeline,
    /** 깊이 정보가 있으면 화면까지의 대략적인 거리(cm) */
    distanceCm: result.metrics?.distanceCm ?? null,
    personalized: profile !== null && profile.thresholds !== DEFAULT_THRESHOLDS,
    error,
    result,
    landmarks,
    warnings,
    calibrated: profile !== null,
    calibrating,
    calibrate,
    clearCalibration,
    takeSessionStats,
  }
}
