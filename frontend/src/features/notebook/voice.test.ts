import { describe, expect, it } from 'vitest'
import { mergeTranscript, speakableText } from './voice'

describe('mergeTranscript', () => {
  it('써 둔 글 뒤에 한 칸 띄우고 붙인다', () => {
    expect(mergeTranscript('트랜잭션', '격리 수준이 뭐야')).toBe('트랜잭션 격리 수준이 뭐야')
    expect(mergeTranscript('', '  정규화 설명해줘 ')).toBe('정규화 설명해줘')
    expect(mergeTranscript('질문 ', '')).toBe('질문 ')
  })
})

describe('speakableText', () => {
  it('인용 번호와 마크다운 기호를 빼고 읽는다', () => {
    expect(speakableText('**정규화**는 중복을 줄여요 [1]. 3NF 까지 [2, 3]\n\n- 끝')).toBe('정규화는 중복을 줄여요 . 3NF 까지 - 끝')
  })
})
