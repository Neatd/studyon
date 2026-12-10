import type { PoseLandmarker } from '@mediapipe/tasks-vision'
import { useCallback, useEffect, useRef, useState, type RefObject } from 'react'
import { evaluatePosture, type PostureMetrics, type PostureResult } from './postureRules'

// 설치된 @mediapipe/tasks-vision 버전과 맞춘다 (package.json 참고)
const WASM_URL = 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@1.3.0/wasm'
const MODEL_URL =
  'https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task'

/** 나쁜 자세가 이 시간 이상 계속되면 경고 1회 */
const WARNING_AFTER_MS = 3000
const DETECT_INTERVAL_MS = 400

let landmarkerPromise: Promise<PoseLandmarker> | null = null

/** 모델은 수 MB 라서 앱 전체에서 한 번만 로드하고 재사용한다 (동적 import 로 첫 화면 번들에서도 제외) */
function loadLandmarker(): Promise<PoseLandmarker> {
  if (!landmarkerPromise) {
    landmarkerPromise = import('@mediapipe/tasks-vision')
      .then(async ({ FilesetResolver, PoseLandmarker }) => {
        const vision = await FilesetResolver.forVisionTasks(WASM_URL)
        return PoseLandmarker.createFromOptions(vision, {
          baseOptions: { modelAssetPath: MODEL_URL, delegate: 'GPU' },
          runningMode: 'VIDEO',
          numPoses: 1,
        })
      })
      .catch((e: unknown) => {
        landmarkerPromise = null
        throw e
      })
  }
  return landmarkerPromise
}

interface Options {
  enabled: boolean
  onWarning?: () => void
}

export function usePostureDetector(videoRef: RefObject<HTMLVideoElement | null>, { enabled, onWarning }: Options) {
  const [modelReady, setModelReady] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<PostureResult>({ status: 'unknown', issues: [] })
  const [warnings, setWarnings] = useState(0)
  const [baseline, setBaseline] = useState<PostureMetrics | null>(null)

  const badSinceRef = useRef<number | null>(null)
  const warnedRef = useRef(false)
  const latestMetricsRef = useRef<PostureMetrics | undefined>(undefined)
  const onWarningRef = useRef(onWarning)
  useEffect(() => {
    onWarningRef.current = onWarning
  }, [onWarning])

  useEffect(() => {
    if (!enabled) return
    let cancelled = false
    let timer: number | undefined

    loadLandmarker()
      .then((landmarker) => {
        if (cancelled) return
        setModelReady(true)
        timer = window.setInterval(() => {
          const video = videoRef.current
          if (!video || video.readyState < 2) return

          const detection = landmarker.detectForVideo(video, performance.now())
          const next = evaluatePosture(detection.landmarks[0], baseline)
          latestMetricsRef.current = next.metrics
          setResult(next)

          // 나쁜 자세가 WARNING_AFTER_MS 이상 지속되면 경고 1회 (같은 구간에서 중복 카운트하지 않음)
          const now = Date.now()
          if (next.status === 'bad') {
            badSinceRef.current ??= now
            if (!warnedRef.current && now - badSinceRef.current >= WARNING_AFTER_MS) {
              warnedRef.current = true
              setWarnings((w) => w + 1)
              onWarningRef.current?.()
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
  }, [enabled, baseline, videoRef])

  /** 지금 자세를 "바른 자세 기준"으로 저장 */
  const calibrate = useCallback(() => {
    if (latestMetricsRef.current) setBaseline(latestMetricsRef.current)
  }, [])

  const resetWarnings = useCallback(() => setWarnings(0), [])

  return { modelReady, error, result, warnings, calibrated: baseline !== null, calibrate, resetWarnings }
}
