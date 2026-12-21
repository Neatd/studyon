import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { useAuthStore } from '@/stores/auth'
import type { ApiProblem, TokenResponse } from './types'

/**
 * 모든 API 호출은 이 인스턴스를 사용한다.
 * - baseURL 을 환경변수로 관리 (기존: 파일마다 http://localhost:8080 하드코딩)
 * - Access Token 자동 첨부
 * - 401 이면 Refresh Token(HttpOnly 쿠키)으로 한 번 갱신 후 원래 요청을 재시도
 */
export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api',
  withCredentials: true,
  // Content-Type 은 지정하지 않는다: 객체는 axios 가 알아서 application/json 으로,
  // FormData(PDF·사진 업로드)는 브라우저가 multipart/form-data; boundary=... 로 붙인다.
  // (기본값을 application/json 으로 두면 axios 1.x 가 FormData 를 JSON 으로 바꿔 파일이 사라진다)
})

api.interceptors.request.use((config) => {
  const token = useAuthStore.getState().accessToken
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// 동시에 여러 요청이 401 을 받아도 refresh 는 한 번만 호출되도록 Promise 를 공유한다
let refreshPromise: Promise<string> | null = null

export async function refreshAccessToken(): Promise<string> {
  if (!refreshPromise) {
    refreshPromise = axios
      .post<TokenResponse>(`${api.defaults.baseURL}/auth/refresh`, null, { withCredentials: true })
      .then(({ data }) => {
        useAuthStore.getState().setSession(data.accessToken, data.member)
        return data.accessToken
      })
      .finally(() => {
        refreshPromise = null
      })
  }
  return refreshPromise
}

type RetriableConfig = InternalAxiosRequestConfig & { _retry?: boolean }

api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiProblem>) => {
    const original = error.config as RetriableConfig | undefined
    const isAuthCall = original?.url?.startsWith('/auth/')
    if (error.response?.status === 401 && original && !original._retry && !isAuthCall) {
      original._retry = true
      try {
        const token = await refreshAccessToken()
        original.headers.Authorization = `Bearer ${token}`
        return api(original)
      } catch {
        useAuthStore.getState().clear()
      }
    }
    return Promise.reject(error)
  },
)

/** 서버의 ProblemDetail.detail 을 사용자에게 보여줄 메시지로 변환 */
export function getErrorMessage(error: unknown, fallback = '요청을 처리하지 못했습니다.'): string {
  if (axios.isAxiosError<ApiProblem>(error)) {
    const problem = error.response?.data
    if (problem?.errors?.length) {
      return problem.errors.map((e) => e.message).join('\n')
    }
    if (problem?.detail) return problem.detail
    if (!error.response) return '서버에 연결할 수 없습니다. 잠시 후 다시 시도해주세요.'
  }
  return fallback
}

export function getErrorCode(error: unknown): string | undefined {
  return axios.isAxiosError<ApiProblem>(error) ? error.response?.data?.code : undefined
}
