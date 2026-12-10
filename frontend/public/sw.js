/*
 * StudyOn 서비스 워커 (빌드 도구 없이 손으로 쓴 최소 구현)
 * - 화면 이동(HTML): 네트워크 우선, 오프라인이면 캐시된 앱 셸 → 새 배포가 바로 반영된다
 * - /assets/* (파일명에 해시가 붙은 JS/CSS): 캐시 우선 → 두 번째 방문부터 즉시 로딩
 * - /api/* 와 다른 출처(LiveKit, MediaPipe 모델 등)는 건드리지 않는다 → 개인 데이터가 캐시에 남지 않음
 */
const VERSION = 'studyon-v1'
const SHELL = ['/', '/favicon.svg', '/manifest.webmanifest', '/icons/icon-192.png']

self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(VERSION).then((cache) => cache.addAll(SHELL)))
  self.skipWaiting()
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== VERSION).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  )
})

self.addEventListener('fetch', (event) => {
  const request = event.request
  const url = new URL(request.url)
  if (request.method !== 'GET' || url.origin !== self.location.origin || url.pathname.startsWith('/api/')) return

  if (request.mode === 'navigate') {
    event.respondWith(
      fetch(request)
        .then((response) => {
          const copy = response.clone()
          caches.open(VERSION).then((cache) => cache.put('/', copy))
          return response
        })
        .catch(() => caches.match('/').then((cached) => cached ?? Response.error())),
    )
    return
  }

  if (url.pathname.startsWith('/assets/') || url.pathname.startsWith('/icons/')) {
    event.respondWith(
      caches.match(request).then(
        (cached) =>
          cached ??
          fetch(request).then((response) => {
            if (response.ok) {
              const copy = response.clone()
              caches.open(VERSION).then((cache) => cache.put(request, copy))
            }
            return response
          }),
      ),
    )
  }
})
