import type { StudyGuide } from '@/api/types'

const ORDINALS = ['첫째', '둘째', '셋째', '넷째', '다섯째', '여섯째', '일곱째', '여덟째', '아홉째', '열째']

/**
 * 학습 가이드를 귀로 듣기 좋은 문장 목록으로 (오디오 요약).
 * 브라우저 음성 합성은 긴 글을 한 번에 읽히면 중간에 끊기는 경우가 있어 문장 단위로 나눠 읽는다.
 */
export function buildAudioScript(guide: Pick<StudyGuide, 'summary' | 'keyPoints' | 'terms'>, title?: string): string[] {
  const lines: string[] = []
  lines.push(title ? `${title} 오디오 요약을 시작할게요.` : '오디오 요약을 시작할게요.')
  lines.push(...splitSentences(guide.summary))
  if (guide.keyPoints.length > 0) {
    lines.push(`꼭 기억할 핵심 ${guide.keyPoints.length}가지예요.`)
    guide.keyPoints.forEach((p, i) => lines.push(`${ORDINALS[i] ?? `${i + 1}번째`}, ${clean(p)}`))
  }
  const terms = guide.terms.slice(0, 5)
  if (terms.length > 0) {
    lines.push('주요 용어도 짚어 볼게요.')
    terms.forEach((t) => lines.push(`${clean(t.term)}. ${clean(t.definition)}`))
  }
  lines.push('여기까지예요. 문제집으로 확인해 보세요.')
  return lines.filter((l) => l.replace(/[.\s]/g, '').length > 0)
}

/** 화면용 기호(굵게·목록·출처 번호)는 읽지 않는다 */
function clean(text: string) {
  return text
    .replace(/\s*\[\d{1,2}]/g, '')
    .replace(/[*_#`>•]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
}

export function splitSentences(text: string): string[] {
  return clean(text)
    .split(/(?<=[.!?。])\s+/)
    .map((s) => s.trim())
    .filter(Boolean)
}
