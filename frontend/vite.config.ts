/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { readFileSync } from 'node:fs'
import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'

// 자세 인식 WASM 은 CDN 에서 받는다. JS(npm 패키지)와 WASM 버전이 어긋나면 런타임에 깨지므로
// 설치된 패키지 버전을 빌드 때 읽어 주소에 넣는다 (Dependabot 이 패키지만 올려도 함께 따라감)
const mediapipeVersion: string = JSON.parse(
  readFileSync(new URL('./node_modules/@mediapipe/tasks-vision/package.json', import.meta.url), 'utf8'),
).version

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  define: {
    __MEDIAPIPE_VERSION__: JSON.stringify(mediapipeVersion),
  },
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    // 개발 중에는 /api 요청을 Spring Boot(8080)로 프록시한다.
    // 브라우저 입장에서는 같은 출처라서 CORS 설정 없이 쿠키(refresh token)가 정상 동작한다.
    // (기존 코드는 모든 파일에 http://localhost:8080 을 하드코딩했음)
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  build: {
    // 화상방(LiveKit SDK) 청크는 해당 화면에 들어갈 때만 지연 로딩되므로 경고 기준을 올린다
    chunkSizeWarningLimit: 800,
  },
  test: {
    globals: true,
    environment: 'node',
    include: ['src/**/*.test.ts'], // e2e/ 는 Playwright 가 실행
  },
})
