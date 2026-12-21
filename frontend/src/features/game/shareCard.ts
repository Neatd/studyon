import type { GameProfile } from '@/api/types'

const W = 1080
const H = 1350

/** "90분" → "1시간 30분" */
export function minutesText(minutes: number) {
  const h = Math.floor(minutes / 60)
  const m = minutes % 60
  if (h === 0) return `${m}분`
  return m === 0 ? `${h}시간` : `${h}시간 ${m}분`
}

/** "2026-12-21" → "12.21" */
function shortDate(iso: string) {
  const [, m, d] = iso.split('-')
  return `${Number(m)}.${Number(d)}`
}

/** 이번 주 기록 카드 (인스타 세로 비율 4:5). 외부 이미지 없이 그려서 canvas 가 오염되지 않는다 */
export function drawWeeklyCard(canvas: HTMLCanvasElement, profile: GameProfile) {
  canvas.width = W
  canvas.height = H
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  const font = (weight: number, size: number) => `${weight} ${size}px Pretendard, 'Apple SD Gothic Neo', 'Noto Sans KR', sans-serif`

  const bg = ctx.createLinearGradient(0, 0, W, H)
  bg.addColorStop(0, '#4f46e5')
  bg.addColorStop(1, '#7c3aed')
  ctx.fillStyle = bg
  ctx.fillRect(0, 0, W, H)
  // 장식 원
  ctx.fillStyle = 'rgba(255,255,255,0.07)'
  ctx.beginPath()
  ctx.arc(W - 80, 120, 260, 0, Math.PI * 2)
  ctx.fill()
  ctx.beginPath()
  ctx.arc(60, H - 60, 200, 0, Math.PI * 2)
  ctx.fill()

  const { week, level } = profile
  ctx.fillStyle = 'rgba(255,255,255,0.8)'
  ctx.font = font(600, 36)
  ctx.fillText(`StudyOn · ${shortDate(week.start)} ~ ${shortDate(week.end)}`, 80, 130)
  ctx.fillStyle = '#fff'
  ctx.font = font(800, 72)
  ctx.fillText(`${profile.nickname}님의 이번 주`, 80, 230, W - 160)

  // 레벨
  ctx.font = font(700, 40)
  ctx.fillText(`Lv.${level.level} ${level.title}`, 80, 320)
  const barW = W - 160
  ctx.fillStyle = 'rgba(255,255,255,0.25)'
  roundRect(ctx, 80, 350, barW, 22, 11)
  ctx.fillStyle = '#fde68a'
  roundRect(ctx, 80, 350, Math.max(22, (barW * profile.levelProgressPercent) / 100), 22, 11)

  // 큰 숫자: 이번 주 XP
  ctx.fillStyle = '#fff'
  ctx.font = font(900, 190)
  const xpText = week.xp.toLocaleString()
  ctx.fillText(xpText, 72, 590)
  const xpWidth = ctx.measureText(xpText).width
  ctx.font = font(700, 52)
  ctx.fillStyle = 'rgba(255,255,255,0.85)'
  ctx.fillText('XP', 72 + xpWidth + 20, 590)

  // 지표 4칸
  const stats: [string, string][] = [
    ['집중', minutesText(week.focusMinutes)],
    ['공부한 날', `${week.studyDays}일`],
    ['문제집', `${week.quizzes}회`],
    ['복습 카드', `${week.cards}장`],
  ]
  stats.forEach(([label, value], i) => {
    const x = 80 + (i % 2) * 470
    const y = 680 + Math.floor(i / 2) * 190
    ctx.fillStyle = 'rgba(255,255,255,0.12)'
    roundRect(ctx, x, y, 450, 160, 28)
    ctx.fillStyle = 'rgba(255,255,255,0.75)'
    ctx.font = font(600, 34)
    ctx.fillText(label, x + 36, y + 58)
    ctx.fillStyle = '#fff'
    ctx.font = font(800, 56)
    ctx.fillText(value, x + 36, y + 128, 380)
  })

  // 리그 순위 + 배지
  ctx.fillStyle = '#fff'
  ctx.font = font(700, 44)
  ctx.fillText(week.globalRank ? `🏆 주간 리그 ${week.globalRank}위 / ${week.players}명` : '🏆 이번 주 리그 도전 중', 80, 1110, W - 160)
  const earned = profile.badges.filter((b) => b.earned).map((b) => b.emoji)
  ctx.font = font(400, 64)
  ctx.fillText(earned.length ? earned.slice(0, 10).join(' ') : '🌱', 80, 1210, W - 160)
  ctx.fillStyle = 'rgba(255,255,255,0.6)'
  ctx.font = font(600, 30)
  ctx.fillText('함께 공부하는 습관, StudyOn', 80, 1290)
}

function roundRect(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  ctx.beginPath()
  ctx.roundRect(x, y, w, h, r)
  ctx.fill()
}

/** 모바일은 공유 시트(이미지 첨부), 안 되면 PNG 다운로드 */
export async function shareCanvas(canvas: HTMLCanvasElement, fileName: string): Promise<'shared' | 'downloaded' | 'cancelled'> {
  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/png'))
  if (!blob) throw new Error('이미지를 만들지 못했어요.')
  const file = new File([blob], fileName, { type: 'image/png' })
  if (navigator.canShare?.({ files: [file] })) {
    try {
      await navigator.share({ files: [file], title: 'StudyOn 이번 주 기록' })
      return 'shared'
    } catch (e) {
      if (e instanceof DOMException && e.name === 'AbortError') return 'cancelled'
    }
  }
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
  return 'downloaded'
}
