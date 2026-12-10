// k6 부하 테스트: 비로그인 방문자가 많이 여는 랭킹 · 스터디 목록 · 접속 수 API
// 실행: k6 run -e BASE_URL=http://localhost:8080 docs/loadtest/ranking.js
// (대량 데이터: SPRING_PROFILES_ACTIVE=local,loadtest 로 서버를 띄우면 회원 2만 · 기록 60만 건이 생성됨)
// 운영 서버에 돌릴 때는 요청 제한(IP 당 분당 300회)에 걸리므로 RATE_LIMIT_API 를 잠시 올리거나 로컬에서 측정한다.
import http from 'k6/http'
import { check, sleep } from 'k6'

export const options = {
  scenarios: {
    visitors: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '30s', target: 50 },
        { duration: '1m', target: 100 },
        { duration: '30s', target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<300'],
  },
}

const BASE = __ENV.BASE_URL || 'http://localhost:8080'

export default function () {
  const responses = http.batch([
    ['GET', `${BASE}/api/rankings/members?period=WEEK&limit=20`],
    ['GET', `${BASE}/api/rankings/studies?period=MONTH&limit=20`],
    ['GET', `${BASE}/api/studies?page=0&size=12`],
    ['GET', `${BASE}/api/presence`],
  ])
  responses.forEach((r) => check(r, { 'status 200': (res) => res.status === 200 }))
  sleep(1)
}
