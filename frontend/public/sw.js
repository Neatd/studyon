/*
 * StudyOn 서비스 워커 (빌드 도구 없이 손으로 쓴 최소 구현)
 * - 화면 이동(HTML): 네트워크 우선, 오프라인이면 캐시된 앱 셸 → 새 배포가 바로 반영된다
 * - /assets/* (파일명에 해시가 붙은 JS/CSS): 캐시 우선 → 두 번째 방문부터 즉시 로딩
 *   설치할 때 precache.json(빌드가 만든 목록)의 파일을 미리 받아, 한 번도 안 연 화면도 오프라인에서 열린다
 * - 자세 인식 WASM·모델(MediaPipe, jsDelivr·Google Storage): 주소에 버전이 있어 캐시 우선, 배포가 바뀌어도 유지
 *   → 한 번 집중 모드를 쓴 기기는 오프라인에서도 자세 인식이 된다
 * - /api/* 와 그 밖의 다른 출처(LiveKit 등)는 건드리지 않는다 → 개인 데이터가 캐시에 남지 않음
 *   (오프라인에서 못 보낸 집중 기록은 앱이 localStorage 에 보관했다가 올린다: src/lib/outbox.ts)
 * - 웹 푸시: 서버가 보낸 알림을 띄우고, 누르면 그 화면을 연다 (이미 열린 창이 있으면 그 창으로)
 */
const VERSION = 'studyon-v3'
const MODELS = 'studyon-models-v1'
const SHELL = ['/', '/favicon.svg', '/manifest.webmanifest', '/icons/icon-192.png']
const MODEL_PREFIXES = ['https://cdn.jsdelivr.net/npm/@mediapipe/', 'https://storage.googleapis.com/mediapipe-models/']

/** 이번 배포의 JS·CSS 를 미리 받고, 지난 배포의 것은 지운다. 실패해도 설치는 계속 (그때그때 받으면 됨) */
async function precache(cache) {
  try {
    const response = await fetch('/precache.json', { cache: 'no-store' })
    if (!response.ok) return
    const { files } = await response.json()
    const keep = new Set(files)
    await Promise.all(files.map((f) => cache.add(f).catch(() => undefined)))
    for (const request of await cache.keys()) {
      const path = new URL(request.url).pathname
      if (path.startsWith('/assets/') && !keep.has(path)) await cache.delete(request)
    }
  } catch {
    // 개발 서버·목록 없음
  }
}

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(VERSION).then(async (cache) => {
      await cache.addAll(SHELL)
      await precache(cache)
    }),
  )
  self.skipWaiting()
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== VERSION && k !== MODELS).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  )
})

self.addEventListener('fetch', (event) => {
  const request = event.request
  const url = new URL(request.url)
  if (request.method !== 'GET') return

  if (MODEL_PREFIXES.some((p) => request.url.startsWith(p))) {
    event.respondWith(
      caches.open(MODELS).then(async (cache) => {
        const cached = await cache.match(request)
        if (cached) return cached
        const response = await fetch(request)
        // <script> 로 불러온 것은 내용을 볼 수 없는 응답(opaque)이지만 그대로 다시 쓸 수 있다
        if (response.ok || response.type === 'opaque') cache.put(request, response.clone()).catch(() => undefined)
        return response
      }),
    )
    return
  }
  if (url.origin !== self.location.origin || url.pathname.startsWith('/api/')) return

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

self.addEventListener('push', (event) => {
  let data = { title: 'StudyOn', body: '', link: '/', tag: 'studyon' }
  try {
    data = { ...data, ...event.data.json() }
  } catch {
    if (event.data) data.body = event.data.text()
  }
  event.waitUntil(
    self.registration.showNotification(data.title, {
      body: data.body,
      tag: data.tag, // 같은 종류는 하나로 묶어 쌓이지 않게
      icon: '/icons/icon-192.png',
      badge: '/icons/icon-192.png',
      data: { link: data.link },
    }),
  )
})

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  const target = new URL(event.notification.data?.link || '/', self.location.origin).href
  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((windows) => {
      const open = windows.find((w) => new URL(w.url).origin === self.location.origin)
      if (open) return open.navigate(target).then((w) => (w ?? open).focus())
      return self.clients.openWindow(target)
    }),
  )
})
