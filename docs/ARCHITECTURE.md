# 아키텍처

StudyOn 은 **서버 한 대(AWS Lightsail 2GB)** 에서 도는 모듈형 모놀리스입니다.
사용자가 늘어도 바로 쪼갤 수 있도록 도메인별 패키지 경계를 지키고, 무거운 일(자세 인식)은 브라우저로,
비싼 일(AI)은 한도·캐시·오프라인 대체로 감쌌습니다.

- [1. 한눈에 보기](#1-한눈에-보기)
- [2. 배포 구성](#2-배포-구성)
- [3. 백엔드 모듈](#3-백엔드-모듈)
- [4. 주요 흐름](#4-주요-흐름)
- [5. 데이터](#5-데이터)
- [6. 설계 결정 기록 (ADR 요약)](#6-설계-결정-기록-adr-요약)
- [7. 품질을 지키는 장치](#7-품질을-지키는-장치)
- [8. 커지면 바꿀 곳](#8-커지면-바꿀-곳)

## 1. 한눈에 보기

```mermaid
flowchart LR
    subgraph Browser["브라우저 (React SPA · PWA)"]
        UI[화면<br/>TanStack Query]
        MP[MediaPipe Pose<br/>자세 추론 · 영상은 기기 안에서만]
        SW[Service Worker<br/>웹 푸시 수신]
        LKC[LiveKit Client]
    end

    UI -- "HTTPS /api (JWT)" --> CADDY[Caddy<br/>TLS · gzip]
    CADDY --> NGINX[Nginx<br/>정적 파일 · 보안 헤더]
    NGINX -- /api --> API[Spring Boot API]
    API --> DB[(MySQL 8.4)]
    API -- "생성 · 스트리밍" --> GEM[Gemini API]
    API -- "암호화한 푸시 (RFC 8291)" --> PUSH[브라우저 푸시 서비스<br/>FCM · Mozilla · Apple]
    PUSH -.-> SW
    LKC <-- "WebRTC (영상)" --> LK[LiveKit Server]
    CADDY -- "wss://livekit." --> LK
    API -- "입장 토큰 (스터디 멤버만)" --> UI
```

| 구성 요소 | 역할 | 메모리 한도 |
|---|---|---|
| Caddy | HTTPS 인증서 자동 발급, `/actuator` 외부 차단, SSE 는 압축하지 않음 | — |
| Nginx (frontend) | SPA 정적 파일, CSP·HSTS 등 [보안 헤더](SECURITY.md#2-응답-헤더), `/api` 프록시 | — |
| Spring Boot | REST API, SSE 스트리밍, 스케줄러(리마인더·주간 리포트·정리) | 700MB (힙 75%) |
| MySQL 8.4 | 유일한 저장소 (세션·캐시 서버 없음) | — |
| LiveKit | 화상 스터디 SFU | — |

## 2. 배포 구성

```mermaid
flowchart TB
    dev[개발자 push] --> GH[GitHub]
    GH --> CI["CI<br/>백엔드 테스트 · 프론트 lint/test/build · Playwright E2E"]
    GH --> SEC["Security<br/>CodeQL · gitleaks · Trivy · npm audit"]
    GH --> PERF["Performance · Load test<br/>(관련 파일이 바뀔 때)"]
    CI -- 통과하면 --> DEPLOY["Deploy<br/>이미지 빌드 → GHCR"]
    GH --> BV["Backup verify (매주)<br/>최근 백업을 임시 MySQL 에 복원"]
    BV -. ssh .-> SERVER
    DEPLOY -- "scp 설정 · ssh 재시작" --> SERVER

    subgraph SERVER["Lightsail 2GB (Ubuntu · Docker Compose)"]
        direction LR
        caddy --- frontend --- backend --- mysql
        livekit
        backup["backup.sh (cron)<br/>mysqldump 최근 7개 보관"]
    end
```

- 비밀 값은 서버의 `/opt/studyon/.env`(권한 600)와 GitHub Secrets 에만 있습니다. 저장소에는 없습니다.
- 배포는 CI 가 통과한 커밋만 진행합니다. 새 컨테이너로 바꾼 뒤 헬스체크(`/actuator/health`, Flyway 포함)가 UP 이 될 때까지 기다리고, 3분 안에 안 되면 배포를 실패로 표시하고 백엔드 로그를 남깁니다.
- **배포 중 요청을 실패시키지 않기**: 2GB 서버라 백엔드를 두 개 띄우는 블루-그린 대신, 백엔드는 처리 중인 요청을 마치고 멈추고(graceful shutdown 20초) 앞단 Caddy 가 재시작하는 30~60초 동안 새 요청을 **최대 90초 붙잡아 두었다가** 새 백엔드로 넘깁니다. 사용자는 오류 대신 "잠깐 느림"을 겪습니다 (연결이 안 된 요청만 다시 보내므로 POST 가 두 번 처리되지 않음).
- Caddyfile 이 바뀐 배포는 같은 Caddy 이미지로 `caddy validate` 를 먼저 돌려, 틀리면 이전 설정으로 계속 서비스하고 배포를 실패로 남깁니다.
- **장애 알림**: 앱이 1분마다 지표를 보고 5xx 증가·응답 지연·DB 대기·메모리·로그인 실패 급증이면 운영자에게 앱 알림·웹 푸시(+ 메일)를 보냅니다. 같은 장애는 1시간에 한 번, 풀리면 "해소" 알림.
- **백업 복원 리허설**: 매주 GitHub Actions 가 서버에서 가장 최근 백업을 임시 MySQL 에 복원해 운영 DB 와 비교합니다. 실패하면 GitHub 이 메일로 알려 줍니다.
- 선택: 메모리가 넉넉하면 `deploy/docker-compose.monitoring.yml` 로 Prometheus + Grafana 를 함께 띄웁니다 ([운영](OPERATIONS.md#4-지표-prometheus)).

## 3. 백엔드 모듈

패키지 = 도메인입니다. 다른 도메인의 리포지토리는 **읽기 집계(XP·리포트·리그)와 탈퇴·스터디 삭제 시 정리**에만 쓰고,
알림·푸시 같은 부수 효과는 이벤트로 넘깁니다 (보내는 쪽이 받는 쪽을 모름).

```mermaid
flowchart TB
    learn["<b>학습</b><br/>notebook · quiz · flashcard · planner · examprep · coach"]
    social["<b>소셜 · 동기 부여</b><br/>study · post · video · presence · together · game · analytics · report"]
    core["<b>핵심</b><br/>member · auth · studylog · subject"]
    ai["<b>ai</b><br/>GeminiClient · 하루 한도 · 검증"]
    notify["<b>notification → push</b><br/>앱 안 알림 · 커밋 후 웹 푸시"]
    global["<b>global · admin</b><br/>보안 · 오류 · 요청 제한 · 캐시 · 운영 지표"]

    learn -- "생성·채점" --> ai
    learn -- "읽기 집계" --> core
    social -- "읽기 집계 (XP·리포트)" --> core
    social -- "오답·복습 기록 읽기" --> learn
    learn & social & core -. "이벤트" .-> notify
```

| 패키지 | 하는 일 |
|---|---|
| `auth` · `member` | JWT + 회전하는 refresh 쿠키, 소셜 로그인, 비밀번호 재설정, 탈퇴(모든 도메인 데이터 정리) |
| `study` · `post` · `video` | 스터디 모집·가입(비관적 락), 게시판, LiveKit 입장 토큰 |
| `together` | 함께 집중: 시작 시각만 저장하고 단계는 계산(`TogetherTimer`), 방 안의 사람은 SSE 연결로(`TogetherHub`) |
| `studylog` · `subject` | 집중 기록 검증·저장, 랭킹(60초 캐시), 연속 기록, 과목·시험 |
| `notebook` · `quiz` · `flashcard` | PDF RAG 질의(SSE), 가이드·마인드맵, 문제집·채점·오답 분석, SM-2 복습 |
| `planner` · `coach` | 규칙으로 뼈대를 짜고 AI 는 문구만 다듬는 7일 계획, 주간 코치 |
| `examprep` | 시험 ↔ 노트북 연결, 개념 숙련도로 준비도·모의고사·간격 반복 계획 (`ExamPrepPlanner` 순수 함수, 저장하지 않고 매번 계산) |
| `game` · `analytics` | XP·배지·리그·챌린지, 학습 패턴 분석과 주간 리포트 — **둘 다 기록에서 계산하는 순수 함수가 핵심** |
| `notification` · `push` | 앱 안 알림 + 커밋 후 웹 푸시 (라이브러리 없이 RFC 8291/8292 구현) |
| `admin` | 운영 지표, 신고 처리, 시스템 상태(앱 안 1분 단위 지표) |

## 4. 주요 흐름

### 4.1 AI 답변 스트리밍 (SSE)

```mermaid
sequenceDiagram
    autonumber
    participant B as 브라우저
    participant A as API (NotebookChatService)
    participant R as 검색 (BM25 · 청크)
    participant G as Gemini
    B->>A: POST /notebooks/{id}/messages/stream
    A->>A: 내 노트북인지 확인 · AI 한도(하루 30회) 차감
    A->>R: 질문과 비슷한 자료 조각 찾기
    R-->>A: 상위 청크 (쪽 번호 포함)
    A->>G: streamGenerateContent (thinkingLevel=low)
    loop 글자가 만들어지는 대로
        G-->>A: 조각
        A-->>B: event: delta
    end
    A->>A: 인용 번호가 실제 청크인지 검증, 저장
    A-->>B: event: done (최종 답변 · 출처)
    Note over A,G: 키가 없거나 실패·한도 초과 → 근거 문장 기반 오프라인 답변
```

- Caddy 는 이 경로만 gzip 을 끄고(조각이 모여서 오는 것 방지), Nginx 는 120초까지 기다립니다.
- 생각 정도를 `low` 로 낮춰 첫 글자까지 18초 → 6~9초로 줄였습니다.

### 4.2 알림과 웹 푸시

```mermaid
sequenceDiagram
    participant S as 도메인 서비스
    participant N as NotificationService
    participant P as PushService
    participant F as 푸시 서비스 (FCM 등)
    S->>N: 이벤트 (가입·새 글·배지·챌린지·주간 리포트 …)
    N->>N: 알림 저장 (같은 트랜잭션)
    N->>P: sendAfterCommit
    Note over P: 트랜잭션이 커밋된 뒤에만 보낸다<br/>(롤백된 일을 알리지 않도록)
    P->>F: aes128gcm 암호화 본문 + VAPID 서명
    F-->>P: 404·410 이면 구독 삭제
```

### 4.3 게임 · 분석: "장부 없이 계산"

```mermaid
flowchart LR
    logs[(study_logs)] & attempts[(quiz_attempts)] & reviews[(flashcard_reviews)] --> agg["기간별 GROUP BY<br/>(회원별 합계 3번)"]
    agg --> xp["Xp · Badges<br/>순수 함수"] --> api1["/api/game/me · /league"]
    logs & attempts & reviews --> la["LearningAnalytics<br/>순수 함수"] --> api2["/api/analytics/me"]
    la --> weekly["월 08:41 지난주 리포트 알림"]
```

XP·리그 순위·리포트를 따로 쌓지 않으므로 기록이 지워지면(탈퇴·문제집 삭제) 자연히 맞춰지고,
규칙을 바꾸면 과거에도 바로 적용됩니다. 대신 매 요청 집계 비용이 들어 전체 리그만 60초 캐시합니다
(부하 테스트로 확인: [PERFORMANCE.md](PERFORMANCE.md#로그인-사용자-여정-부하-테스트)).

### 4.4 오프라인 집중 모드

```
집중 종료 → POST /api/study-logs {…, clientId: UUID}
   ├─ 성공 → 끝
   └─ 연결 끊김·5xx·401 → localStorage 보관함 (주인 memberId 와 함께)   ← src/lib/outbox.ts
연결됨(online 이벤트·1분마다) → OfflineSync 가 오래된 것부터 하나씩 다시 POST
   └─ 서버: (member_id, client_id) 가 이미 있으면 새로 저장하지 않고 그 기록을 돌려줌 (V28 유일 인덱스)
연결 없이 앱 열기 → 서비스 워커가 화면(precache.json 으로 미리 받은 JS·CSS)과 MediaPipe 모델을 캐시에서
   → 쿠키로 로그인 확인 실패(응답 없음) + 이 기기의 마지막 로그인 → status 'offline': 집중 모드만, 연결되면 다시 로그인
```

- 다시 보내도 같은 실패(400 잘못된 기록, 403 그사이 나간 스터디)는 버리고 알린다. 401 은 다시 로그인하면 올라가므로 남긴다.
- 다른 사람이 같은 기기로 로그인하면 그 사람의 보관함만 올린다 (주인이 다른 기록은 원래 주인이 로그인할 때까지 남음).
- TanStack Query 의 mutation 은 기본으로 오프라인이면 멈춰 기다리므로, 기록 저장만 `networkMode: 'always'` 로 바로 시도한다.

## 5. 데이터

- 스키마는 **Flyway** 가 관리합니다(`db/migration`, V1~V22). 운영에서 실행된 마이그레이션은 고치지 않고 새 번호를 추가합니다.
- 테스트는 H2(MySQL 모드)로 빠르게, 잠금·성능처럼 DB 동작이 중요한 것은 Testcontainers 로 **진짜 MySQL 8.4** 에서 확인합니다.
- H2 예약어(`value`, `key`, `user`, `order`)는 컬럼 이름으로 쓰지 않습니다 (실제로 한 번 깨진 적이 있음).
- 큰 JSON 을 컬럼에 넣는 대신 줄 단위 코덱(마인드맵·계획·오답 분석)으로 저장해 라이브러리 없이 읽고 씁니다.

전체 ERD 는 [README](../README.md#erd) 에 있습니다.

## 6. 설계 결정 기록 (ADR 요약)

| # | 결정 | 이유 | 대가 |
|---|---|---|---|
| 1 | **모듈형 모놀리스** + 이벤트 | 혼자 운영, 서버 1대. 배포·트랜잭션이 단순 | 도메인 경계를 코드 리뷰로 지켜야 함 |
| 2 | 캐시는 **Caffeine(메모리)**, Redis 없음 | 서버 1대라 공유 캐시가 필요 없음, 메모리 절약 | 서버가 2대가 되면 Redis 로 이동 (요청 제한도 같이) |
| 3 | **자세 인식은 브라우저**(MediaPipe) | 영상이 서버로 가지 않음(개인정보), 서버 비용 0 | 저사양 기기에서 느릴 수 있어 lite 모델로 자동 전환 |
| 4 | AI 는 **한도 + 검증 + 오프라인 대체** | 키가 없어도·실패해도 기능이 동작해야 함, 비용 상한 | 오프라인 결과는 품질이 낮음 (화면에 표시) |
| 5 | AI 출력은 **JSON 을 받아 검증** | 문제·카드·계획이 깨진 채 저장되지 않게 | 실패하면 한 번 더 / 오프라인으로 |
| 6 | 웹 푸시를 **JDK 만으로 구현** | 의존성 최소화, RFC 예제로 검증 가능 | 코드량 증가 (테스트로 보완) |
| 7 | XP·리포트는 **기록에서 계산** | 데이터 정합성, 규칙 변경이 쉬움 | 읽을 때 집계 비용 → 캐시·인덱스·부하 테스트 |
| 8 | 모니터링은 **앱 안 1분 샘플링**이 기본 | 2GB 서버에 Grafana 까지는 메모리가 아까움 | 24시간만 보관, 재시작하면 초기화 → 필요하면 Grafana 프로필 |
| 11 | 무중단 대신 **"요청 붙잡기" 배포** (Caddy `lb_try_duration` + graceful shutdown) | 블루-그린은 백엔드 2개 = 메모리 1.4GB 라 2GB 서버에 안 맞음 | 배포 중 요청이 최대 수십 초 느려짐, 90초 넘게 못 뜨면 그때는 오류 |
| 12 | 장애 알림을 **앱이 스스로** 판단 | 외부 모니터링 서비스·서버 없이 바로 동작 | 앱이 통째로 죽으면 못 알림 → 배포 헬스체크·(선택) 외부 업타임 감시가 보완 |
| 9 | 요청 제한은 **메모리 고정 윈도우** | 서버 1대에서 충분, 의존성 없음 | 여러 대에서는 Redis 필요 |
| 10 | 시간은 **주입한 Clock** 으로만 | 자정·월요일 경계 테스트가 흔들리지 않게 | 모든 서비스가 Clock 을 받아야 함 |
| 13 | 함께 집중은 **SSE + 계산하는 타이머** (WebSocket·매초 폴링 X) | 서버→브라우저 한 방향이면 충분하고, 기존 인증(Authorization 헤더)·Caddy 를 그대로 씀. 타이머는 시작 시각만 보내고 각자 계산하므로 소식은 "들어옴·나감·자리 비움·시작·멈춤" 때만 | 연결 목록이 서버 메모리에 있어 서버가 2대가 되면 Redis Pub/Sub 로 변경 알림을 나눠야 함. 배포 때는 연결을 먼저 닫고 브라우저가 다시 붙음 |

| 14 | 2단계 인증 대기·기기 로그아웃 목록은 **메모리(Caffeine)**, refresh 는 **DB(기기 = sessionId)** | Access Token 은 상태가 없어 기기 하나만 즉시 막으려면 `sid` 를 검사할 목록이 필요. 서버 1대라 메모리로 충분하고, 항목은 Access 수명(15분)만큼만 살아 작음 | 재시작하면 목록이 비어 이미 로그아웃시킨 기기의 Access 가 남은 수명(최대 15분) 동안 통할 수 있음. 서버 2대면 Redis |
| 15 | 제품 지표는 **하루 한 줄 활동 표 + 서버에서 계산** (외부 분석 도구·이벤트 스트림 X) | 개인정보(내용·IP 없이 날짜·기능만)가 서비스 밖으로 나가지 않고, 정의를 코드·테스트로 고정. 메모리에서 거르니 쓰기는 하루 활성 회원 × 기능 수 | 클릭·화면 단위 분석(어디서 멈추는지)은 못 함. 회원이 수만 명이면 열 때마다 계산 대신 일별 집계 |
| 16 | 오프라인 기록은 **localStorage 보관함 + 기록 번호(clientId)로 서버가 중복 제거** (Background Sync·IndexedDB X) | 기록 하나가 작은 JSON 이라 localStorage 로 충분하고 모든 브라우저에서 같게 동작. 응답을 못 받고 끊긴 경우의 재전송도 번호로 한 번만 저장 | 앱(탭)이 열려 있어야 올라감 (Background Sync 는 Safari 미지원). iOS Safari 는 7일 넘게 안 쓰면 저장소를 지울 수 있어 그 전에 한 번 연결돼야 함 |

## 7. 품질을 지키는 장치

| 종류 | 무엇을 | 어디서 |
|---|---|---|
| 단위 테스트 | 순수 함수(XP·배지·분석·SM-2·시험 대비 계획·함께 집중 타이머·푸시 암호화·파서) | JUnit, Vitest |
| 통합 테스트 | API 권한(남의 자원 404·403), 검증, 알림 연쇄 | MockMvc + H2 |
| 동시성·성능 | 정원 초과 방지 락, 랭킹 쿼리 실행 계획 | Testcontainers MySQL, `perf.yml` |
| 부하 | 로그인 사용자 여정 100 VU | k6, `loadtest.yml` |
| E2E | 주요 화면 흐름 28개 (오프라인은 실제 서비스 워커로) | Playwright (가짜 API) |
| 보안 | 정적 분석·비밀 값·의존성·설정·운영 헤더 | `security.yml`, [SECURITY.md](SECURITY.md) |
| 운영 | 요청·오류·응답 시간 목표(300ms)·자원 | 운영 → 시스템 상태, `/actuator/prometheus` |

## 8. 커지면 바꿀 곳

1. **서버 2대 이상**: Caffeine → Redis(랭킹·리그 캐시, 요청 제한, 2단계 로그인 대기·로그아웃시킨 기기), 스케줄러는 ShedLock 으로 한 대만 실행, 함께 집중 방의 변경 알림은 Redis Pub/Sub
2. **AI 사용량 증가**: 스트리밍을 가상 스레드로, 문제집 생성은 큐(비동기 작업)로 분리
3. **기록이 수천만 건**: 리그·분석·제품 지표용 일별 집계 테이블(배치)로 읽기 비용 고정
4. **관측**: Grafana 프로필 상시화, 앱 밖에서 보는 업타임 감시 추가 (앱 안 알림은 이미 있음)
5. **배포**: 메모리가 넉넉해지면 백엔드 2개 + 순차 교체(진짜 무중단)
