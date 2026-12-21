/** 긴 변을 maxSide 이하로 줄인 크기 (이미 작으면 그대로) */
export function fitWithin(width: number, height: number, maxSide: number): { width: number; height: number } {
  const longest = Math.max(width, height)
  if (longest <= maxSide || longest === 0) return { width, height }
  const scale = maxSide / longest
  return { width: Math.round(width * scale), height: Math.round(height * scale) }
}

export const MAX_SIDE = 2000
export const MAX_PHOTOS = 10

/**
 * 휴대폰 사진(3~5MB, 4000px)을 글자 읽기에 충분한 크기(긴 변 2000px, JPEG 85%)로 줄인다 → 장당 300~600KB.
 * createImageBitmap 은 EXIF 회전을 반영해 세로 사진이 눕지 않는다. iPhone HEIC 도 Safari 에서는 여기서 JPEG 로 바뀐다.
 */
export async function shrinkPhoto(file: File): Promise<Blob> {
  const bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' })
  try {
    const { width, height } = fitWithin(bitmap.width, bitmap.height, MAX_SIDE)
    const canvas = document.createElement('canvas')
    canvas.width = width
    canvas.height = height
    const ctx = canvas.getContext('2d')
    if (!ctx) throw new Error('사진을 처리하지 못했어요.')
    ctx.fillStyle = '#fff' // 투명 PNG 의 배경이 검게 나오지 않게
    ctx.fillRect(0, 0, width, height)
    ctx.drawImage(bitmap, 0, 0, width, height)
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.85))
    if (!blob) throw new Error('사진을 처리하지 못했어요.')
    return blob
  } finally {
    bitmap.close()
  }
}
