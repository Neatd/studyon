import { useEffect, useRef, useState } from 'react'

/**
 * 웹캠 스트림을 video 엘리먼트에 연결한다. enabled 가 false 가 되거나 언마운트되면 카메라를 끈다.
 */
export function useCamera(enabled: boolean) {
  const videoRef = useRef<HTMLVideoElement>(null)
  const [error, setError] = useState<string | null>(null)
  const [ready, setReady] = useState(false)

  useEffect(() => {
    if (!enabled) return
    let stream: MediaStream | null = null
    let cancelled = false

    navigator.mediaDevices
      ?.getUserMedia({ video: { width: 640, height: 480, facingMode: 'user' }, audio: false })
      .then(async (s) => {
        if (cancelled) {
          s.getTracks().forEach((t) => t.stop())
          return
        }
        stream = s
        const video = videoRef.current
        if (video) {
          video.srcObject = s
          await video.play().catch(() => undefined)
          setReady(true)
        }
      })
      .catch(() => setError('카메라를 사용할 수 없습니다. 브라우저의 카메라 권한을 확인해주세요.'))

    return () => {
      cancelled = true
      stream?.getTracks().forEach((t) => t.stop())
      setReady(false)
    }
  }, [enabled])

  return { videoRef, ready, error }
}
