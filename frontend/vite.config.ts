/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { readFileSync } from 'node:fs'
import { fileURLToPath, URL } from 'node:url'
import { defineConfig, type Plugin } from 'vite'

// 자세 인식 WASM 은 CDN 에서 받는다. JS(npm 패키지)와 WASM 버전이 어긋나면 런타임에 깨지므로
// 설치된 패키지 버전을 빌드 때 읽어 주소에 넣는다 (Dependabot 이 패키지만 올려도 함께 따라감)
const mediapipeVersion: string = JSON.parse(
  readFileSync(new URL('./node_modules/@mediapipe/tasks-vision/package.json', import.meta.url), 'utf8'),
).version

/**
 * 오프라인 집중 모드: 빌드한 JS·CSS 목록을 precache.json 으로 내보내, 서비스 워커가 설치될 때 미리 받아 둔다
 * (안 그러면 한 번도 안 연 화면은 오프라인에서 못 염). 화상방(LiveKit)은 어차피 연결이 필요해 뺀다.
 */
function precacheManifest(): Plugin {
  return {
    name: 'studyon-precache-manifest',
    apply: 'build',
    generateBundle(_options, bundle) {
      const files = Object.keys(bundle)
        .filter((f) => f.startsWith('assets/') && /\.(js|css)$/.test(f) && !f.startsWith('assets/StudyRoomPage-'))
        .sort()
      this.emitFile({ type: 'asset', fileName: 'precache.json', source: JSON.stringify({ files: files.map((f) => `/${f}`) }) })
    },
  }
}

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss(), precacheManifest()],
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
