import { useEffect, useRef } from 'react'
import type { PoseLandmark, PostureStatus } from './postureRules'

// 상체 자세 판정에 쓰는 점과 선만 그린다 (코, 눈, 귀, 어깨)
const POINTS = [0, 2, 5, 7, 8, 11, 12]
const LINES: [number, number][] = [
  [11, 12], // 어깨
  [2, 5], // 눈
  [7, 2],
  [5, 8],
]

const COLORS: Record<PostureStatus, string> = {
  good: '#10b981',
  bad: '#f43f5e',
  unknown: '#94a3b8',
}

/** 카메라 영상 위에 인식된 관절을 그려서, 사용자가 무엇을 기준으로 판정되는지 볼 수 있게 한다 */
export function PoseOverlay({ landmarks, status }: { landmarks: PoseLandmark[] | null; status: PostureStatus }) {
  const canvasRef = useRef<HTMLCanvasElement>(null)

  useEffect(() => {
    const canvas = canvasRef.current
    const ctx = canvas?.getContext('2d')
    if (!canvas || !ctx) return
    const { width, height } = canvas.getBoundingClientRect()
    canvas.width = width
    canvas.height = height
    ctx.clearRect(0, 0, width, height)
    if (!landmarks) return

    const color = COLORS[status]
    const visible = (i: number) => (landmarks[i]?.visibility ?? 1) > 0.5
    ctx.strokeStyle = color
    ctx.fillStyle = color
    ctx.lineWidth = 3

    // 어깨 중심 → 코 (목 기울기)
    if ([0, 11, 12].every(visible)) {
      const midX = ((landmarks[11].x + landmarks[12].x) / 2) * width
      const midY = ((landmarks[11].y + landmarks[12].y) / 2) * height
      ctx.setLineDash([6, 6])
      ctx.beginPath()
      ctx.moveTo(midX, midY)
      ctx.lineTo(landmarks[0].x * width, landmarks[0].y * height)
      ctx.stroke()
      ctx.setLineDash([])
    }
    for (const [a, b] of LINES) {
      if (!visible(a) || !visible(b)) continue
      ctx.beginPath()
      ctx.moveTo(landmarks[a].x * width, landmarks[a].y * height)
      ctx.lineTo(landmarks[b].x * width, landmarks[b].y * height)
      ctx.stroke()
    }
    for (const i of POINTS) {
      if (!visible(i)) continue
      ctx.beginPath()
      ctx.arc(landmarks[i].x * width, landmarks[i].y * height, 5, 0, Math.PI * 2)
      ctx.fill()
    }
  }, [landmarks, status])

  // 영상과 같이 좌우 반전(-scale-x-100)해서 거울처럼 보이게 한다
  return <canvas ref={canvasRef} className="pointer-events-none absolute inset-0 size-full -scale-x-100" />
}
