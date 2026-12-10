import { defineConfig, devices } from '@playwright/test'

/**
 * E2E 테스트: 실제 프로덕션 빌드(vite preview)를 브라우저로 띄우고, API 는 테스트 안에서 가짜 응답(route mock)으로 대체한다.
 * 백엔드 없이 화면 흐름(로그인 → 대시보드, 라우트 가드, 검색 URL 동기화)을 검증한다.
 *
 * 로컬에 설치된 Chrome 을 쓰려면: PW_CHANNEL=chrome npm run test:e2e
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['github'], ['list']] : 'list',
  use: {
    baseURL: 'http://localhost:4173',
    trace: 'retain-on-failure',
    locale: 'ko-KR',
    timezoneId: 'Asia/Seoul',
    // 서비스 워커가 요청을 가로채면 page.route 가짜 응답이 적용되지 않으므로 테스트에서는 끈다
    serviceWorkers: 'block',
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'], channel: process.env.PW_CHANNEL || undefined },
    },
  ],
  webServer: {
    command: 'npm run build && npx vite preview --port 4173 --strictPort',
    url: 'http://localhost:4173',
    reuseExistingServer: !process.env.CI,
    timeout: 120_000,
  },
})
