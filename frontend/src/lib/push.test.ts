import { describe, expect, it } from 'vitest'
import { urlBase64ToUint8Array } from './push'

describe('웹 푸시 공개키 변환', () => {
  it('base64url (패딩 없음) 을 바이트로', () => {
    // 0xfb 0xff 0xfe → 표준 base64 "+//+" → url-safe "-__-"
    expect([...urlBase64ToUint8Array('-__-')]).toEqual([0xfb, 0xff, 0xfe])
    expect([...urlBase64ToUint8Array('AQID')]).toEqual([1, 2, 3])
    expect([...urlBase64ToUint8Array('AQ')]).toEqual([1])
  })

  it('P-256 공개키(87자)는 65바이트, 첫 바이트 0x04', () => {
    const key = 'BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8'
    const bytes = urlBase64ToUint8Array(key)
    expect(bytes).toHaveLength(65)
    expect(bytes[0]).toBe(4)
  })
})
