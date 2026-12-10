# StudyOn — 자세까지 챙겨주는 온라인 캠스터디

> 스터디원과 화상으로 함께 공부하는 동안, 브라우저 안의 AI가 실시간으로 자세를 확인해 알려주는 스터디 플랫폼

2023년 캡스톤디자인 팀 프로젝트([2023Capstone-Team4](https://github.com/2023Capstone-Team4))에서 **백엔드를 맡았던 프로젝트를 혼자 풀스택으로 다시 설계·구현**했습니다.
원본 코드에서 프론트엔드와 연결되지 않던 원인을 분석하고, 인증·동시성·보안·배포까지 실서비스 수준으로 개선하는 것을 목표로 했습니다.


## 주요 기능

| 기능 | 설명 |
| --- | --- |
| 🔐 회원 / 인증 | JWT Access Token + HttpOnly 쿠키 Refresh Token (Rotation), Google·Kakao 소셜 로그인 ([설정](docs/SOCIAL_LOGIN.md)) |
| 📚 스터디 | 개설 · 검색(카테고리/키워드) · 가입/탈퇴 · 정원 관리 · 스터디장 권한 |
| 📝 게시판 | 스터디 멤버 전용 게시판, 작성자 수정 / 작성자·스터디장 삭제, 홈 피드 |
| 🎥 화상 스터디 | LiveKit(WebRTC) 화상방, 스터디 멤버만 입장 토큰 발급, **채팅**과 스터디원 **집중·자세 상태 공유** |
| 🧍 실시간 자세 감지 | MediaPipe Pose 로 **브라우저 내 추론** — 6가지 자세 문제(어깨·고개 기울어짐, 고개 치우침, 거북목, 화면 거리, 구부정함) 판정, EMA 흔들림 보정, 4초 평균 기준 자세, 관절 오버레이 |
| ⏱️ 학습 기록 | 집중 타이머(일시정지 제외), **세션 자세 점수**, 자세 문제별 횟수, 50분 휴식 알림, 오늘/7일 통계와 자세 리포트 |
| 🎯 목표 · 연속 학습 | 하루 목표 시간과 달성률, 🔥 연속 학습일, 12주 잔디 캘린더 |
| 🤖 AI 학습 코치 | 최근 7일 기록을 **Gemini** 가 분석한 주간 리포트 (출력 검증 + 실패 시 규칙 기반 대체, 하루 횟수 제한) |
| 🏆 랭킹 | 일/주/월 개인·스터디 집중 시간 랭킹 (DB 집계) |

## 기술 스택

| 영역 | 기술 |
| --- | --- |
| Backend | Java 21, Spring Boot 4.1, Spring Security 7 (OAuth2 Resource Server / JWT), Spring Data JPA (Hibernate), Flyway, springdoc-openapi |
| Database | MySQL 8.4 (운영), H2 (로컬 실행 · 테스트) |
| Frontend | React 19, TypeScript 7, Vite 8, TanStack Query v5, Zustand, React Router, React Hook Form + Zod, Tailwind CSS v4 |
| Realtime / AI | LiveKit (WebRTC SFU), MediaPipe Tasks Vision (Pose Landmarker), Gemini API (REST 직접 호출) |
| 관측성 / 보안 | Micrometer + Prometheus 지표, ECS JSON 로그 + requestId, IP별 요청 수 제한, OAuth2 Client (Google·Kakao) |
| Infra / DevOps | AWS Lightsail, Docker, Docker Compose, Caddy(HTTPS), Nginx, GitHub Actions (CI/CD), GHCR |
| Test | JUnit 5 + MockMvc 통합 테스트, **Testcontainers(MySQL) 동시성 테스트**, Vitest 단위 테스트, **Playwright E2E** |

## 아키텍처

```mermaid
flowchart LR
    subgraph Browser
        UI[React SPA]
        MP[MediaPipe Pose<br/>브라우저 내 자세 추론]
        LKC[LiveKit Client]
    end

    UI -- "/api (JWT)" --> NG[Nginx]
    NG --> BE[Spring Boot API]
    BE --> DB[(MySQL)]
    BE -- "입장 토큰 발급<br/>(스터디 멤버만)" --> UI
    LKC <-- "WebRTC" --> LK[LiveKit Server]
    MP -. "영상은 기기 밖으로<br/>나가지 않음" .- UI
```

- 프론트와 API를 같은 도메인(`/api`)으로 서빙해 CORS 없이 쿠키 기반 Refresh Token을 안전하게 사용합니다. (개발: Vite 프록시, 배포: Nginx 리버스 프록시)
- 자세 판정은 브라우저에서 끝나고, 서버에는 **세션 결과(집중 시간, 경고 횟수)만** 저장합니다.

## 원본 프로젝트 대비 개선 (Before → After)

원본 백엔드에서 프론트엔드 연동이 실패하던 원인을 코드 리뷰로 찾고, 구조부터 다시 설계했습니다.

| 문제 (원본) | 원인 | 개선 |
| --- | --- | --- |
| 서버 기동 실패 가능 | `List<Category>` 필드에 JPA 매핑 없음 | `@ElementCollection` + 별도 테이블, Flyway로 스키마 버전 관리 |
| 비로그인 시 홈 화면 공백 | 세션이 없으면 `NullPointerException` → 500 | Spring Security + `@LoginMember` 리졸버, 인증 실패는 일관된 401 |
| 두 번째 스터디 개설 시 500 | 스터디장을 `@OneToOne` 으로 매핑 → unique 제약 | `@ManyToOne` 으로 수정, 도메인 테스트 추가 |
| 중복 가입 가능 | 엔티티를 `==`(주소)로 비교 | DB 유니크 제약 + id 비교 |
| 정원 초과 가능 | 동시 가입 시 인원 확인/증가가 원자적이지 않음 | `SELECT ... FOR UPDATE` 비관적 락 |
| 검색 결과 안 보임 | 검색 API만 `List` 반환, 프론트는 `Page` 기대 | 공통 `PageResponse<T>` 로 응답 형태 통일 |
| 비밀번호 노출 | 평문 저장 + 엔티티를 그대로 JSON 응답 | BCrypt, 요청/응답 DTO(record) 분리 |
| DB 접속 정보 공개 | `application.yml` 에 RDS 비밀번호 커밋 | 환경변수 + `.env` (gitignore) |
| 재시작마다 데이터 삭제 | `ddl-auto: create` 로 공용 DB 사용 | `ddl-auto: none` + Flyway 마이그레이션 |
| GET 으로 데이터 변경 | `GET /study/join/{id}` | REST 규칙: `POST /api/studies/{id}/members` |
| 에러 응답 제각각 | `400 "no session"`, `200 null`, `500` 혼재 | RFC 9457 **ProblemDetail** + 에러 코드 |
| 화상방 서버 없음 | 프론트가 부르는 `localhost:5000` 서버 코드가 없음 | 백엔드에서 LiveKit 토큰 발급 (멤버 권한 검사) |
| 웹캠 이미지 서버 업로드 | 0.5초마다 base64 이미지를 Flask 서버로 전송 | MediaPipe 브라우저 추론 → 개인정보·트래픽·서버 비용 제거 |
| 자세 판정 버그 | 한 방향만 검사, 픽셀(20px) 고정 기준 | 양방향 · 어깨 너비 대비 비율 · 개인 기준 자세 보정 |
| 하드코딩된 가짜 통계 | 홈의 "0시간 32분", "4회" 고정 값 | 학습 기록 API + 7일 차트 |
| API 주소 하드코딩 | 모든 파일에 `http://localhost:8080` | axios 인스턴스 + 환경변수, 401 시 자동 토큰 갱신 |
| 테스트·배포 없음 | 수동 실행, 테스트 코드 없음 | 테스트 43개 + E2E 4개를 CI 에서 실행, 통과하면 Lightsail 자동 배포 |

## 설계 포인트 

<details>
<summary><b>왜 세션 대신 JWT + Refresh Token Rotation 인가?</b></summary>

- Access Token(15분)은 메모리에만 두고 `Authorization` 헤더로 전송 → CSRF 대상이 아님, localStorage 미사용으로 XSS 탈취 위험 감소
- Refresh Token(14일)은 `HttpOnly; SameSite=Strict; Path=/api/auth` 쿠키 → JS 접근 불가, 다른 사이트 요청에 첨부되지 않음
- DB에는 토큰 원문이 아닌 **SHA-256 해시**만 저장, 사용 즉시 폐기하고 새로 발급(Rotation) → 탈취된 토큰 재사용 감지
- 비밀번호 변경 시 모든 기기의 Refresh Token 폐기
- 별도 JWT 라이브러리 없이 Spring Security 내장 Nimbus `JwtEncoder/JwtDecoder` 사용
</details>

<details>
<summary><b>스터디 정원 동시성 제어</b></summary>

마지막 한 자리에 두 명이 동시에 가입하면 둘 다 "자리 있음"을 보고 가입할 수 있습니다.
가입/탈퇴 시 스터디 행을 `PESSIMISTIC_WRITE`(SELECT ... FOR UPDATE)로 잠근 뒤 인원을 확인·증가시키고,
`(study_id, member_id)` 유니크 제약을 최종 방어선으로 둡니다. 목록 조회 성능을 위해 인원 수는 `member_count` 컬럼으로 반정규화했습니다.
</details>

<details>
<summary><b>JPA 성능 / 안정성</b></summary>

- `open-in-view: false` — 영속성 컨텍스트를 서비스 계층으로 한정, 컨트롤러에서는 DTO만 다룸
- 목록 조회는 `join fetch` / `@EntityGraph` 로 N+1 제거, `default_batch_fetch_size` 설정
- 랭킹은 애플리케이션이 아닌 DB에서 `GROUP BY` 집계 (JPQL 생성자 프로젝션)
- 클라이언트가 보낸 정렬 필드를 그대로 쓰지 않고 서버가 정한 정렬만 허용 (임의 필드 정렬로 인한 500 방지)
</details>

<details>
<summary><b>자세 인식을 서버에서 브라우저로 옮긴 이유</b></summary>

원본은 0.5초마다 웹캠 캡처를 서버로 업로드해 OpenPose(Caffe)로 추론했습니다.
사용자 수 × 초당 2장의 이미지 업로드와 GPU 추론 비용, 그리고 **얼굴 영상이 서버로 전송되는 개인정보 문제**가 있었습니다.
MediaPipe Pose Landmarker(WASM/WebGPU)를 브라우저에서 실행해 영상이 기기를 떠나지 않게 하고, 판정 로직은 순수 함수로 분리해 단위 테스트했습니다(`postureRules.test.ts`).
</details>

<details>
<summary><b>학습 기록 위변조 방지</b></summary>

학습 기록은 클라이언트가 보내므로, 서버에서 세션 길이(24시간 이하), 미래 시각 여부, `집중 시간 ≤ 세션 길이` 를 검증합니다.
시각은 `Instant`(UTC)로 받아 서버의 `Clock`(Asia/Seoul)으로 변환해 "오늘" 계산이 서버 시간대에 의존하지 않도록 했습니다.
</details>

<details>
<summary><b>AI 코치: LLM 을 믿지 않는 설계</b></summary>

- 프롬프트에는 **서버가 계산한 숫자만** 넣고 닉네임·게시글 같은 사용자 입력은 넣지 않음 → 프롬프트 인젝션 여지 제거
- JSON 응답 모드 + **출력 검증**(필드 누락, 타입, 길이, 항목 수) → 통과하지 못하면 **규칙 기반 리포트로 대체**(`source=RULE`)
- 외부 API 호출 중에는 DB 트랜잭션을 잡지 않음 (통계 조회 / 저장을 짧은 트랜잭션으로 분리), 연결 5초·응답 20초 타임아웃
- 하루 생성 횟수 제한으로 비용 상한을 둠, AI/RULE 별 응답 시간을 지표로 기록 → RULE 비율이 오르면 장애·검증 실패를 의심
- 파서/검증은 네트워크 없이 단위 테스트 (`GeminiResponseParserTest`)
</details>

<details>
<summary><b>자세 판정 알고리즘</b></summary>

MediaPipe 의 코·눈·어깨 랜드마크(0~1 정규화 좌표)로 측정값 6개를 계산하고, 모두 **어깨 너비 대비 비율**로 바꿔 카메라 거리·해상도와 무관하게 만듭니다.

| 판정 | 측정 | 기준 |
|---|---|---|
| 어깨 기울어짐 | 양 어깨를 이은 선의 각도 | 8° 초과 |
| 고개 기울어짐 | 양 눈을 이은 선의 각도 | 12° 초과 |
| 고개 치우침 | 코와 어깨 중심의 가로 거리 / 어깨 너비 | 0.3 초과 |
| 거북목·고개 숙임 | 어깨 중심~코 높이 / 어깨 너비 | 기준 자세의 80% 미만 |
| 화면에 너무 가까움 | 어깨 너비 | 기준 자세의 1.25배 초과 |
| 구부정함 | 어깨 중심의 세로 위치 | 기준 자세보다 화면 높이 7% 이상 아래 (기준 자세가 있을 때만) |

- 프레임마다 튀는 값을 **지수이동평균(EMA)** 으로 부드럽게 해서 오탐을 줄이고, 나쁜 자세가 **3초 이상** 이어질 때만 경고합니다.
- "기준 잡기"는 4초 동안의 평균을 저장해 개인 체형·카메라 위치에 맞춥니다.
- **자세 점수** = 자세를 판정할 수 있었던 시간 중 바른 자세였던 시간의 비율. 판정 규칙은 순수 함수로 분리해 단위 테스트(13개)로 검증합니다.
</details>

<details>
<summary><b>운영: 작은 서버를 지키는 장치</b></summary>

- **요청 수 제한**: 로그인·회원가입은 IP 당 1분 10회(브루트포스 방지), 나머지 API 300회. 서버 1대라 메모리 고정 윈도우로 충분하고, 여러 대가 되면 Redis 로 옮겨야 함
- **requestId**: 모든 응답에 `X-Request-Id`, 같은 값이 JSON 로그에 남아 사용자 문의를 로그 한 줄로 추적
- **비즈니스 지표**: 로그인 성공/실패, 학습 기록 수와 자세 점수 분포, AI 코치 응답 시간 → `/actuator/prometheus` (외부 차단)
- **동시성 검증**: H2 는 잠금 동작이 MySQL 과 달라서, 비관적 락이 정원 초과를 막는지 Testcontainers 로 **진짜 MySQL 8.4** 에서 10명 동시 가입을 재현해 확인
</details>

## ERD

```mermaid
erDiagram
    members ||--o{ member_interests : has
    members ||--o{ refresh_tokens : owns
    members ||--o{ studies : leads
    members ||--o{ study_members : joins
    studies ||--o{ study_members : has
    studies ||--o{ posts : has
    members ||--o{ posts : writes
    members ||--o{ study_logs : records
    studies |o--o{ study_logs : "optional"

    members {
        bigint id PK
        varchar email UK
        varchar password
        varchar nickname
        varchar provider
        int daily_goal_minutes
    }
    studies {
        bigint id PK
        varchar name
        varchar category
        int max_members
        int member_count
        bigint leader_id FK
    }
    study_members {
        bigint id PK
        bigint study_id FK
        bigint member_id FK
        varchar role
    }
    posts {
        bigint id PK
        bigint study_id FK
        bigint author_id FK
        varchar title
        text content
    }
    study_logs {
        bigint id PK
        bigint member_id FK
        bigint study_id FK
        datetime started_at
        int focus_seconds
        int posture_warnings
        int posture_score
    }
    study_logs ||--o{ study_log_posture_issues : has
    members ||--o{ coach_reports : receives
```

## API

전체 명세는 서버 실행 후 **Swagger UI** (`http://localhost:8080/swagger-ui.html`)에서 확인할 수 있습니다.

| Method | Path | 설명 | 인증 |
| --- | --- | --- | --- |
| POST | `/api/auth/signup` · `/login` · `/refresh` · `/logout` | 회원가입 / 로그인 / 토큰 갱신 / 로그아웃 | - |
| GET | `/api/auth/providers` · `/api/oauth2/authorization/{google\|kakao}` | 사용 가능한 소셜 로그인 / 소셜 로그인 시작 | - |
| GET · PATCH · DELETE | `/api/members/me` | 내 정보 / 프로필 수정 / 탈퇴 | ✅ |
| PATCH | `/api/members/me/password` · `/api/members/me/goal` | 비밀번호 변경 / 하루 목표 시간 | ✅ |
| GET | `/api/categories` | 카테고리 목록 | - |
| GET · POST | `/api/studies` | 스터디 검색 / 개설 | 개설만 ✅ |
| GET | `/api/studies/me` · `/recruiting` | 내 스터디 / 가입 가능한 스터디 | ✅ |
| GET · PATCH · DELETE | `/api/studies/{id}` | 상세 / 수정 / 삭제(스터디장) | 수정·삭제 ✅ |
| GET · POST | `/api/studies/{id}/members` | 멤버 목록 / 가입 | 가입 ✅ |
| DELETE | `/api/studies/{id}/members/me` | 탈퇴 | ✅ |
| GET · POST | `/api/studies/{id}/posts` | 게시글 목록 / 작성 (멤버) | ✅ |
| GET · PATCH · DELETE | `/api/posts/{id}` | 게시글 상세 / 수정 / 삭제 | ✅ |
| GET | `/api/posts/feed` | 내 스터디 새 글 | ✅ |
| POST | `/api/studies/{id}/video-token` | 화상방 입장 토큰 (멤버) | ✅ |
| POST · GET | `/api/study-logs` · `/api/study-logs/me` | 학습 기록 저장 / 목록 | ✅ |
| GET | `/api/study-logs/me/summary` | 오늘 + 7일 통계, 자세 점수, 자세 문제별 횟수 | ✅ |
| GET | `/api/study-logs/me/goal-status` | 목표 달성률, 연속 학습일, 12주 잔디 | ✅ |
| POST · GET | `/api/coach/reports` · `/api/coach/reports/latest` | AI 코치 리포트 생성 / 최근 리포트 | ✅ |
| GET | `/api/rankings/members` · `/studies` | 집중 시간 랭킹 (`period=DAY\|WEEK\|MONTH`) | - |

에러 응답 예시 (RFC 9457):

```json
{ "type": "about:blank", "title": "Conflict", "status": 409, "detail": "스터디 정원이 가득 찼습니다.", "code": "STUDY_FULL" }
```

## 실행 방법

### 1) 로컬 개발 (DB 설치 없이)

```bash
# 백엔드: H2 인메모리 DB + 데모 데이터로 실행 (Java 21 필요)
cd backend
./gradlew bootRun
# → http://localhost:8080/swagger-ui.html

# 프론트엔드 (Node 22 이상)
cd frontend
npm install
npm run dev
# → http://localhost:5173  (데모 계정: demo@studyon.dev / password1234)
# 배포 서버도 기본으로 같은 데모 계정이 만들어집니다 (DEMO_DATA=false 로 끌 수 있음)
```

화상 스터디까지 확인하려면 LiveKit 서버를 함께 띄웁니다.

```bash
docker run --rm -p 7880:7880 -p 7881:7881 -p 7882:7882/udp \
  -e LIVEKIT_KEYS="devkey: local-livekit-secret-change-me-0123456789" \
  livekit/livekit-server --dev --bind 0.0.0.0 --node-ip 127.0.0.1
```

### 2) Docker Compose (MySQL + 백엔드 + 프론트 + LiveKit)

```bash
cp .env.example .env   # 비밀값 수정
docker compose up --build
# → http://localhost:3000
```

### 3) AWS 배포 (Lightsail + GitHub Actions)

`main` 에 푸시하면 CI 통과 후 백엔드/프론트 이미지를 GHCR 에 올리고, Lightsail 서버에서 Docker Compose(MySQL · Spring Boot · Nginx · LiveKit · Caddy HTTPS)로 자동 배포합니다.
처음 설정하는 순서는 [docs/DEPLOY_AWS.md](docs/DEPLOY_AWS.md) 를 참고하세요.

### 테스트

```bash
(cd backend && ./gradlew test)   # 통합(MockMvc + H2 + Flyway) + 단위 + Testcontainers(MySQL, Docker 필요) — 43개
(cd frontend && npm test)        # 자세 판정 규칙 단위 테스트 — 13개
(cd frontend && npm run test:e2e) # Playwright E2E (프로덕션 빌드 + API mock) — 4개
```

GitHub Actions 가 push / PR 마다 백엔드 테스트와 프론트엔드 lint · 단위 테스트 · build · E2E 를 실행하고, 통과하면 Lightsail 에 자동 배포합니다.

## 프로젝트 구조

```
studyon/
├─ backend/                     # Spring Boot (도메인별 패키지)
│  └─ src/main/java/com/studyon/
│     ├─ global/                # 설정, 보안(JWT), 에러(ProblemDetail), 공통
│     ├─ auth/                  # 회원가입·로그인·Refresh Token
│     ├─ member/                # 회원
│     ├─ study/                 # 스터디·멤버십 (비관적 락)
│     ├─ post/                  # 게시판
│     ├─ studylog/              # 학습 기록·통계·랭킹·목표/연속일
│     ├─ coach/                 # AI 학습 코치 (Gemini + 규칙 기반)
│     ├─ auth/oauth/            # Google·Kakao 소셜 로그인
│     └─ video/                 # LiveKit 입장 토큰
│  └─ src/main/resources/db/migration/   # Flyway
├─ frontend/                    # React + TypeScript
│  └─ src/
│     ├─ api/                   # axios 클라이언트, TanStack Query 쿼리/뮤테이션
│     ├─ features/posture/      # MediaPipe 자세 인식, 관절 오버레이, 자세 리포트 (+ 단위 테스트)
│     ├─ features/focus/        # 집중 타이머, 휴식 알림, 기록 저장
│     ├─ features/goal/ coach/ room/  # 목표·잔디, AI 코치 카드, 화상방 채팅·상태 공유
│     ├─ pages/  components/  stores/
│  └─ e2e/                      # Playwright E2E
├─ deploy/                     # 운영 compose, Caddy, LiveKit 설정, 백업 스크립트
├─ docs/                       # AWS 배포, 소셜 로그인 설정 가이드
├─ docker-compose.yml
└─ .github/workflows/ci.yml
```

## 원본 팀 프로젝트

- 원본 저장소: [springboot_team4](https://github.com/2023Capstone-Team4/springboot_team4) · [react_team4](https://github.com/2023Capstone-Team4/react_team4) · [openpose_team4](https://github.com/2023Capstone-Team4/openpose_team4)
- 원본에서 제 역할: 백엔드 (Spring Boot API, DB 설계) 
- 이 저장소: 위 프로젝트를 바탕으로 기획을 유지한 채 전체 코드를 새로 작성
