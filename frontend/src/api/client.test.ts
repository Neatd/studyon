import type { InternalAxiosRequestConfig } from 'axios'
import { describe, expect, it } from 'vitest'
import { api } from './client'

/** 실제로 보내지 않고, 어댑터 직전의 요청(본문·헤더)만 잡는다 */
async function captured(data: unknown) {
  let seen: InternalAxiosRequestConfig | undefined
  await api.post('/x', data, {
    adapter: async (config) => {
      seen = config
      return { data: {}, status: 200, statusText: 'OK', headers: {}, config }
    },
  })
  return seen!
}

describe('api client', () => {
  it('FormData 는 그대로 보낸다 (JSON 으로 바뀌면 PDF·사진 파일이 사라진다)', async () => {
    const form = new FormData()
    form.append('files', new Blob(['x'], { type: 'image/jpeg' }), 'photo-1.jpg')
    const config = await captured(form)
    expect(config.data).toBeInstanceOf(FormData)
    expect(String(config.headers.getContentType() ?? '')).not.toContain('application/json')
  })

  it('객체는 JSON 으로 보낸다', async () => {
    const config = await captured({ title: '노트' })
    expect(config.data).toBe('{"title":"노트"}')
    expect(config.headers.getContentType()).toContain('application/json')
  })
})
