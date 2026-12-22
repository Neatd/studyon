# StudyOn — 자세까지 챙겨주는 온라인 캠스터디

> 스터디원과 화상으로 함께 공부하는 동안, 브라우저 안의 AI가 실시간으로 자세를 확인해 알려주는 스터디 플랫폼

2023년 캡스톤디자인 팀 프로젝트([2023Capstone-Team4](https://github.com/2023Capstone-Team4))에서 **백엔드를 맡았던 프로젝트를 혼자 풀스택으로 다시 설계·구현**했습니다.
원본 코드에서 프론트엔드와 연결되지 않던 원인을 분석하고, 인증·동시성·보안·배포까지 실서비스 수준으로 개선하는 것을 목표로 했습니다.
**AI 노트북**(강의 PDF 를 올리면 출처를 달아 답하고, 학습 가이드·문제집·간격 반복 카드를 만드는 기능)으로 "함께 공부하는 곳"에서 "혼자서도 끝까지 공부하는 곳"으로 넓혔고,
**실제 사용자를 받는 서비스**를 가정해 가입 동의·비밀번호 찾기·온보딩·추천·초대·알림·신고/운영자 화면을 더하고, **학습 기록 60만 건**으로 성능을 측정했습니다.

**🔗 데모: https://16-178-197-143.sslip.io** (데모 계정 `demo@studyon.dev` / `password1234`)


## 주요 기능

| 기능 | 설명 |
| --- | --- |
| 🔐 회원 / 인증 | JWT Access Token + HttpOnly 쿠키 Refresh Token (Rotation, 재사용 감지), Google·Kakao 소셜 로그인 ([설정](docs/SOCIAL_LOGIN.md)), **2단계 인증(인증 앱 OTP + 복구 코드)**, 로그인한 기기 목록·기기별 로그아웃, 새 기기 로그인 알림 |
| 📚 스터디 | 개설 · 검색(카테고리/키워드) · 가입/탈퇴 · 정원 관리 · 스터디장 권한 |
| 📝 게시판 | 스터디 멤버 전용 게시판, 작성자 수정 / 작성자·스터디장 삭제, 홈 피드 |
| 🎥 화상 스터디 | LiveKit(WebRTC) 화상방, 스터디 멤버만 입장 토큰 발급, **채팅**과 스터디원 **집중·자세 상태 공유** |
| ⏱ **함께 집중** | 카메라 없이 스터디원끼리 **같은 뽀모도로**(집중·휴식·라운드)를 돌리기. 누가 방에 있고 누가 자리를 비웠는지 **SSE 로 실시간** 표시, 시작하면 방에 없는 스터디원에게 알림, 라운드가 끝날 때 자리에 있던 시간만 학습 기록으로 저장 |
| 🧍 실시간 자세 감지 | MediaPipe Pose 로 **브라우저 내 추론** — 7가지 자세 문제 판정(**3D 깊이로 머리 앞으로 내밂** 포함), 화면 거리(cm) 추정, 개인 맞춤 기준, 히스테리시스, 실시간 자세 품질 0~100과 분 단위 그래프, 문제별 스트레칭 안내, 기기 성능에 맞춘 모델 자동 선택 |
| ⏱️ 학습 기록 | 집중 타이머(일시정지 제외), **세션 자세 점수**, 자세 문제별 횟수, 50분 휴식 알림, 오늘/7일 통계와 자세 리포트 |
| 📴 **오프라인 집중 모드** | 인터넷이 끊겨도 집중 타이머·자세 알림은 그대로, 기록은 **기기에 보관했다가 연결되면 자동으로 올림**(기록마다 번호를 붙여 두 번 보내도 한 번만 저장). 연결 없이 앱을 다시 열어도 서비스 워커가 화면·자세 인식 모델을 내줌 |
| 🎯 목표 · 연속 학습 | 하루 목표 시간과 달성률, 🔥 연속 학습일, 12주 잔디 캘린더 |
| 📚 **AI 노트북** | PDF·텍스트·**필기·교재 사진**(AI 가 글자를 읽음, 브라우저에서 2000px 로 줄여 올림) 자료를 올리면 **자료에 근거해 출처(쪽 번호)를 달아 답변**(글자가 만들어지는 대로 **스트리밍**, 멈추기 가능), 학습 가이드(요약·핵심·용어, **마인드맵**, 브라우저 음성으로 듣는 **오디오 요약**), **문제집**(객관식·OX·단답, 난이도·주제 선택) 생성·채점·해설, **🎤 말로 질문하기**(브라우저 받아쓰기)·**🔊 답변 읽어 주기** ([설계](docs/AI_NOTEBOOK.md)) |
| 🔁 간격 반복 복습 | SM-2 플래시카드, **틀린 문제는 자동으로 오답 카드**, 키보드로 빠르게 복습, 대시보드 "오늘 복습 N장" |
| 🤖 AI 학습 코치 | 최근 7일 기록을 **Gemini** 가 분석한 주간 리포트 (출력 검증 + 실패 시 규칙 기반 대체, 하루 횟수 제한) |
| 📖 과목 · 시험 D-day | 집중 세션마다 과목 지정, 최근 7/30일 과목별 공부 시간·비율, 시험 D-day 카드 |
| 🏆 랭킹 | 일/주/월 개인·스터디 집중 시간 랭킹 — 기록 60만 건에서 **월간 386ms → 67ms** ([성능 측정](docs/PERFORMANCE.md)) |
| 👥 스터디 진행 현황 | 스터디장이 정한 1인 주간 목표, 멤버별 이번 주 공부 시간·달성률·지금 공부 중 |
| 📲 **웹 푸시 알림** | 앱을 닫아도 휴대폰·PC 로 스터디 소식·공유된 문제집·목표 달성 알림, 저녁 9시 "연속 기록이 끊기기 전" 리마인더. 암호화(RFC 8291)와 VAPID 서명(RFC 8292)을 **라이브러리 없이 JDK 만으로** 구현하고 RFC 예제로 검증, 구독 주소는 실제 푸시 서비스만 허용(SSRF 방지), VAPID 키는 서버가 자동 생성·보관 |
| 🗓️ **AI 학습 플래너** | 시험 D-day · 최근 2주 과목별 공부 시간 · 하루 목표 · 복습 카드로 **7일 계획을 25분 단위로** 자동 배분 (가까운 시험 우선, 덜 한 과목 먼저, 과목 섞기, 시험 단계별 할 일). 뼈대는 규칙으로 정하고 AI 는 할 일 문구만 다듬음. 오늘 블록은 실제 공부 기록으로 진행률 표시, ▶ 시작으로 그 과목 집중 모드 |
| 📝 **시험 대비 모드** | 시험에 AI 노트북(시험 범위)을 연결하면 개념 숙련도로 **준비도**를 계산하고, 시험 날까지 **모의고사(D-14·7·3, 처음엔 진단)**·**약점 개념 간격 반복**(약점 매일, 익히는 중 이틀, 숙련 6일)·아직 안 푼 개념·D-1 총정리를 날짜별로 배치. 모의고사는 약한 개념 위주 15문제, 회차별 점수 추이. 계획은 저장하지 않고 열 때마다 다시 짜서 문제를 풀면 바로 바뀜 |
| 🎓 **AI 튜터** | ① 튜터 모드: 답 대신 질문으로 스스로 떠올리게 이끌고 다음 답을 채점(AI 없이는 근거 문장 빈칸으로) ② "왜 틀렸을까?": 헷갈린 지점·정답 이유·구분 요령·같은 개념 새 연습 문제(한 번 만들면 저장) ③ 개념별 숙련도: 문제마다 개념을 붙이고 풀이·복습 결과를 최근일수록 크게 반영해 숙련/익히는 중/약점으로, 약한 개념 3개로 약점 집중 문제집 |
| 🎮 **레벨 · 배지 · 주간 리그** | 집중·문제집·복습을 **XP 로 환산**(별도 장부 없이 기록에서 계산 → 기록이 지워지면 XP 도 같이), 레벨과 칭호, 12종 배지(처음 받는 순간 저장 + 알림), 매주 월요일 새로 시작하는 전체·스터디 XP 리그(60초 캐시), 이번 주 기록을 **이미지 카드로 공유**(canvas, 모바일은 공유 시트) |
| 📊 **학습 분석 리포트** | 최근 4주 **요일×시간 히트맵**(세션을 걸친 시간마다 겹친 만큼 나눠 담기), 시간대별 집중률(집중 ÷ 앉아 있던 시간)·자세 점수, 세션 길이별 집중·자세(어디서 흐트러지는지), 과목별 최근 4주 vs 이전 4주, 5주 추이(집중·자세·문제집 정답률·카드 기억률), 규칙 기반 인사이트("60분이 넘으면 자세 점수가 15점 떨어져요"), **월요일 아침 지난주 리포트 알림** |
| 🏁 **스터디 챌린지** | 스터디원 누구나 "N일 동안 각자 집중 5시간 / 문제집 5회 / 카드 100장 / 500 XP" 챌린지를 열고(진행 중 3개까지), 멤버별 진행도와 달성 인원 표시, 스터디원에게 알림 |
| 🏆 **함께 푸는 문제집** | AI 노트북에서 만든 문제집을 스터디에 공유 → 스터디원에게 알림, **첫 도전 점수로 순위**(다시 풀면 최고 점수로 표시), 직접 푼 사람에게만 "많이 틀린 문제" 정답률 공개 |
| 🧭 온보딩 · 추천 · 초대 | 가입 직후 3단계 온보딩, 관심 분야 + 최근 활동량 기반 스터디 추천(추천 이유 표시), 초대 링크(코드 재발급) |
| 🔔 알림 · 접속 현황 | 스터디 가입·새 글·목표 달성·연속 학습 알림, "지금 N명 공부 중" |
| 🛡️ 신고 · 운영자 | 글·스터디 신고(3명 신고 시 자동 숨김), 운영자 지표(가입·활성·학습)와 신고 처리 화면, **제품 지표**(DAU·WAU·MAU·고착도, 가입 퍼널, 주별 재방문표, 기능별 사용 — [정의](docs/PRODUCT_METRICS.md)), **시스템 상태**(1분 단위 요청·5xx·300ms 응답 목표·힙·CPU·DB 커넥션·캐시 적중률, 별도 서버 없이 앱 안에서) |
| ✉️ 계정 | 약관·개인정보 동의(버전 관리), 비밀번호 재설정 메일(SMTP 미설정 시 로그로 대체), PWA 설치 |

## 기술 스택

| 영역 | 기술 |
| --- | --- |
| Backend | Java 21, Spring Boot 4.1, Spring Security 7 (OAuth2 Resource Server / JWT), Spring Data JPA (Hibernate), Flyway, springdoc-openapi |
| Database | MySQL 8.4 (운영), H2 (로컬 실행 · 테스트) |
| Frontend | React 19, TypeScript 7, Vite 8, TanStack Query v5, Zustand, React Router, React Hook Form + Zod, Tailwind CSS v4 |
| Realtime / AI | LiveKit (WebRTC SFU), MediaPipe Tasks Vision (Pose Landmarker), Gemini API (REST 직접 호출, JSON 모드), PDFBox, BM25 검색(직접 구현) |
| 관측성 / 보안 | Micrometer + Prometheus 지표, ECS JSON 로그 + requestId, IP별 요청 수 제한, OAuth2 Client (Google·Kakao) |
| 성능 | Caffeine 캐시, 커버링 인덱스, JDBC 배치 대량 데이터 생성, k6 |
| Infra / DevOps | AWS Lightsail, Docker, Docker Compose, Caddy(HTTPS), Nginx(CSP·HSTS), GitHub Actions (CI/CD · 보안 점검 · 부하 테스트), GHCR, (선택) Prometheus + Grafana |
| Test | JUnit 5 + MockMvc 통합 테스트, **Testcontainers(MySQL) 동시성 테스트·성능 측정**, Vitest 단위 테스트, **Playwright E2E**, **k6 부하 테스트**, **AI 답변 품질 평가(정답 세트 45문항, CI·주간)**, CodeQL · gitleaks · Trivy · ZAP |

## 아키텍처

> 배포도·모듈 지도·요청 흐름·설계 결정은 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), 보안 대응은 [docs/SECURITY.md](docs/SECURITY.md) 에 정리했어요.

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
- 토큰마다 기기 번호(`sid`)를 넣어 **기기 하나만 즉시 로그아웃** 가능 (Access Token 도 그 자리에서 거절), 쓴 Refresh Token 이 다시 오면 탈취로 보고 그 기기를 끊고 알림
- 2단계 인증은 TOTP(RFC 6238)를 JDK 만으로 구현, 비밀값은 AES-GCM 암호화 저장, 같은 코드 재사용·무차별 대입(5회) 차단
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

MediaPipe 의 코·눈·귀·어깨 랜드마크로 측정값을 계산합니다. 2D 값(0~1 정규화 좌표)은 모두 **어깨 너비 대비 비율**로 바꿔 카메라 거리·해상도와 무관하게 만들고, 정면 카메라의 2D 좌표로는 구분이 안 되는 "머리를 앞으로 내밂"은 **월드 랜드마크(미터 단위 3D)** 의 깊이로 판정합니다.

| 판정 | 측정 | 기준 |
|---|---|---|
| 어깨 기울어짐 | 양 어깨를 이은 선의 각도 | 8° 초과 |
| 고개 기울어짐 | 양 눈을 이은 선의 각도 | 12° 초과 |
| 고개 치우침 | 코와 어깨 중심의 가로 거리 / 어깨 너비 | 0.3 초과 |
| 거북목·고개 숙임 | 어깨 중심~코 높이 / 어깨 너비 | 기준 자세의 80% 미만 |
| 머리 앞으로 내밂 (3D) | (어깨 깊이 − 귀 깊이) / 실제 어깨 너비 | 기준 자세보다 0.18 초과 (기준이 없으면 0.55 초과) |
| 화면에 너무 가까움 | 어깨 너비, 추정 거리 | 기준 자세의 1.25배 초과 (기준이 없으면 추정 거리 40cm 미만) |
| 구부정함 | 어깨 중심의 세로 위치 | 기준 자세보다 화면 높이 7% 이상 아래 (기준 자세가 있을 때만) |

- 프레임마다 튀는 값을 **지수이동평균(EMA)** 으로 부드럽게 해서 오탐을 줄이고, 나쁜 자세가 **3초 이상** 이어질 때만 경고합니다.
- "기준 잡기"는 4초 동안의 평균을 저장하고, 그동안의 흔들림(평균 + 3σ)으로 **개인 맞춤 기준**을 만듭니다. 원래 어깨가 조금 기운 체형이면 기준을 넓혀 "항상 경고"를 막되, 기본값의 2배를 넘지 않습니다.
- **히스테리시스**: 이미 경고 중인 문제는 기준의 85%까지 좋아져야 풀려서, 경계값 근처에서 경고가 깜빡이지 않습니다.
- **화면 거리** = 실제 어깨 너비(월드 좌표, m) ÷ (2·tan(화각/2) × 화면 속 어깨 너비 비율). 일반 웹캠 화각 65°를 가정한 대략값으로, 권장 50~70cm 와 함께 보여줍니다.
- **자세 품질(0~100)**: 경고는 넘었다/안 넘었다지만, 품질은 각 항목이 기준에 얼마나 가까운지를 연속값으로 깎아 실시간 게이지와 분 단위 그래프로 보여줍니다.
- 같은 문제로 경고가 3번 쌓이면 그 문제에 맞는 **스트레칭**(턱 당기기, 가슴 펴기 등)을 권합니다.
- **모델 자동 선택**: 코어가 넉넉한 기기는 정확한 full 모델로 시작하고, 추론 시간 중앙값이 60ms 를 넘으면 lite 로 내립니다.
- **자세 점수** = 자세를 판정할 수 있었던 시간 중 바른 자세였던 시간의 비율. 판정 규칙은 순수 함수로 분리해 단위 테스트(23개)로 검증합니다.
</details>

<details>
<summary><b>AI 노트북: 비용 0원으로 돌아가는 RAG, LLM 을 믿지 않는 설계</b></summary>

- **검색은 임베딩 없이 BM25**: 한국어는 조사 때문에 "트랜잭션은"과 "트랜잭션"이 다른 단어가 되므로 한글은 2글자 조각(bigram)으로 색인합니다. 노트북 하나는 조각 수백 개라 요청마다 메모리 색인을 만들어도 수 ms 이고, 임베딩 API 비용·벡터 DB 가 필요 없습니다.
- **출처 강제**: 관련 조각에 번호를 붙여 넣고 "자료로만, [번호]로 인용"하게 한 뒤, 준 적 없는 번호는 본문에서도 지웁니다. 화면에서 번호를 누르면 원문 조각을 보여 줘 사용자가 직접 확인할 수 있습니다.
- **출력 검증**: 문제집은 보기 중복, 보기에 없는 정답("3번", "C" 같은 표기는 보기 문장으로 변환), 범위 밖 근거 번호, 중복 문제를 걸러내고, 요청 수의 60% 이상 통과하지 못하면 버립니다.
- **AI 가 없어도 동작**: 키가 없거나 하루 한도(회원당 30회)를 넘으면 자료 문장으로 핵심어·요약·빈칸 문제·카드를 만드는 **오프라인 모드**로 대체합니다. 테스트도 이 경로로 끝까지 돕니다.
- **프롬프트 인젝션**: PDF 안의 "이전 지시를 무시해" 같은 문장은 데이터일 뿐이라고 명시하고, 결과는 검증된 필드만 텍스트로 렌더링합니다(HTML 해석 없음).
- **원본 미저장**: PDF 는 텍스트만 추출하고 버립니다(저장 공간·개인정보). 파일 확장자 대신 `%PDF` 서명으로 형식을 확인합니다.
</details>

<details>
<summary><b>대용량 데이터에서 랭킹 쿼리 개선 (측정 기반)</b></summary>

랭킹은 비로그인 방문자도 보는 화면인데, 기간 안의 모든 학습 기록을 합산하는 가장 무거운 읽기입니다.

1. **2단계 집계**: `members` 를 조인한 뒤 GROUP BY 하면 기록 수만큼 조인이 일어납니다. `study_logs` 만으로 회원별 합계 상위 20명을 먼저 구하고, 닉네임은 20건만 PK 로 조회합니다.
2. **커버링 인덱스** `(started_at, member_id, focus_seconds)`: 기간으로 범위를 좁힌 뒤 테이블을 읽지 않고 인덱스만으로 합산합니다.
3. **60초 캐시** (Caffeine): 1분 늦게 반영돼도 되는 화면이라 같은 요청은 메모리에서 응답합니다.

실제 MySQL 8.4 에 회원 2만 · 학습 기록 60만 건을 넣고 측정했습니다(GitHub Actions, p50):

| | 주간 랭킹 | 월간 랭킹 |
|---|---:|---:|
| 예전 (조인 후 집계, 단일 인덱스) | 153 ms | 386 ms |
| 커버링 인덱스만 추가 | 81 ms | 349 ms |
| **2단계 집계 + 커버링 인덱스** | **23 ms** | **67 ms** |
| + 캐시 적중 | < 0.1 ms | < 0.1 ms |

인덱스만으로는 월간 랭킹이 10% 빨라지는 데 그쳤고, 실행 계획에서 30만 행 조인을 확인한 뒤 **조인을 없앤 쿼리 구조 변경**으로 5.7배를 얻었습니다. 바꾼 쿼리가 예전과 같은 순위를 내는지도 테스트로 검증합니다. → [docs/PERFORMANCE.md](docs/PERFORMANCE.md)

**처리 한계 측정 (k6 계단식, 운영과 같은 2코어·MySQL 조건, 2년 치 기록 회원)**: 동시 400 VU · 초당 약 525건까지 p95 약 100ms, 실패 0건.
처음 세운 가설(DB 조회)은 측정으로 틀린 것을 확인했고, **JFR 프로파일링으로 요청마다 하던 회원 2만 명 정렬**(CPU 의 60%)을 찾아
순위표 캐시로 JVM CPU 를 절반으로 줄였습니다. 지금 병목은 같은 CPU 를 나눠 쓰는 MySQL 이라 다음 단계는 DB 분리입니다.
</details>

<details>
<summary><b>알림: 도메인끼리 모르게 (이벤트)</b></summary>

스터디 가입·새 글·목표 달성 서비스는 `ApplicationEventPublisher` 로 이벤트만 발행하고, 알림 모듈이 구독해 저장합니다.
발행한 쪽 트랜잭션 안에서 동기로 처리해 원래 작업이 롤백되면 알림도 함께 롤백됩니다(유령 알림 없음).
브라우저는 30초마다 **안 읽은 개수만** 조회하고(탭이 백그라운드면 멈춤), 목록은 종을 열 때만 불러옵니다.
WebSocket 없이도 서버 1대에서 충분히 가볍고, 사용자가 늘면 SSE·Web Push 로 바꿀 수 있게 발행 쪽은 그대로 둡니다.
</details>

<details>
<summary><b>1인 운영을 가정한 신고 처리</b></summary>

- 같은 대상은 한 사람이 한 번만 신고(유니크 제약), 본인 글·스터디는 신고 불가
- **서로 다른 3명**이 신고하면 운영자가 보기 전이라도 자동으로 숨김 → 운영자가 '문제없음'으로 처리하면 복구
- 숨긴 스터디는 검색·추천·초대·가입에서 빠지지만 기존 멤버는 계속 접근, 숨긴 글은 작성자만 열람
- 운영자는 권한 테이블 없이 `ADMIN_EMAILS` 환경변수로 지정 (코드·DB 수정 없이 변경)
</details>

<details>
<summary><b>운영: 작은 서버를 지키는 장치</b></summary>

- **요청 수 제한**: 로그인·회원가입은 IP 당 1분 10회(브루트포스 방지), 나머지 API 300회. 서버 1대라 메모리 고정 윈도우로 충분하고, 여러 대가 되면 Redis 로 옮겨야 함
- **requestId**: 모든 응답에 `X-Request-Id`, 같은 값이 JSON 로그에 남아 사용자 문의를 로그 한 줄로 추적
- **비즈니스 지표**: 로그인 성공/실패, 학습 기록 수와 자세 점수 분포, AI 코치 응답 시간 → `/actuator/prometheus` (외부 차단)
- **동시성 검증**: H2 는 잠금 동작이 MySQL 과 달라서, 비관적 락이 정원 초과를 막는지 Testcontainers 로 **진짜 MySQL 8.4** 에서 10명 동시 가입을 재현해 확인
- **"지금 N명 공부 중"**: 집중 타이머가 도는 동안 30초 heartbeat, 90초 무응답이면 제외하는 메모리 집계 (DB 쓰기 없음, Prometheus 게이지)
- **시간에 흔들리지 않는 테스트**: 한국 시간 자정 직후 CI 에서 '오늘' 기록 테스트가 깨진 경험 → 테스트 Clock 을 항상 한낮이 되는 시간대로 주입
- **도메인·메일 없이도 동작**: 주소는 `.env` 의 `DOMAIN` 한 줄에서 HTTPS·CORS·화상 서버·메일 링크가 모두 파생, SMTP 가 없으면 메일 내용을 로그로 대체 → [docs/EMAIL_AND_DOMAIN.md](docs/EMAIL_AND_DOMAIN.md)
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
        varchar terms_version
        datetime last_login_at
    }
    studies {
        bigint id PK
        varchar name
        varchar category
        int max_members
        int member_count
        bigint leader_id FK
        varchar invite_code UK
        int weekly_goal_minutes
        boolean hidden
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
        bigint subject_id FK
        datetime started_at
        int focus_seconds
        int posture_warnings
        int posture_score
    }
    study_logs ||--o{ study_log_posture_issues : has
    members ||--o{ coach_reports : receives
    members ||--o{ subjects : owns
    subjects |o--o{ study_logs : "optional"
    members ||--o{ exams : plans
    members ||--o{ notifications : receives
    members ||--o{ reports : files
    members ||--o{ password_reset_tokens : requests

    subjects {
        bigint id PK
        bigint member_id FK
        varchar name
        varchar color
    }
    exams {
        bigint id PK
        bigint member_id FK
        varchar title
        date exam_date
    }
    notifications {
        bigint id PK
        bigint member_id FK
        varchar type
        varchar title
        datetime read_at
    }
    reports {
        bigint id PK
        bigint reporter_id FK
        varchar target_type
        bigint target_id
        varchar reason
        varchar status
    }
```

> 컬럼 일부만 표시했습니다. 전체 스키마는 `backend/src/main/resources/db/migration` 의 Flyway 스크립트(V1~V13)를 참고하세요.

## API

전체 명세는 서버 실행 후 **Swagger UI** (`http://localhost:8080/swagger-ui.html`)에서 확인할 수 있습니다.

| Method | Path | 설명 | 인증 |
| --- | --- | --- | --- |
| POST | `/api/auth/signup` · `/login` · `/refresh` · `/logout` | 회원가입 / 로그인 / 토큰 갱신 / 로그아웃 | - |
| POST | `/api/auth/2fa` | 로그인 2단계 (인증 앱 코드 또는 복구 코드) | - |
| GET · POST | `/api/me/security/2fa` · `/setup` · `/enable` · `/disable` · `/recovery-codes` | 2단계 인증 상태 / 등록 / 켜기 / 끄기 / 복구 코드 새로 받기 | ✅ |
| GET · DELETE | `/api/me/security/sessions` · `/sessions/{id}` | 로그인한 기기 / 기기별 로그아웃 (목록 DELETE = 다른 기기 모두) | ✅ |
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
| GET · POST · DELETE · PUT | `/api/studies/{id}/together` · `/stream`(SSE) · `/away` | 함께 집중: 상태 / 방에 들어가기 / 시작(스터디원) / 멈추기(시작한 사람·스터디장) / 자리 비움 | ✅ |
| POST · GET | `/api/study-logs` · `/api/study-logs/me` | 학습 기록 저장 / 목록 | ✅ |
| GET | `/api/study-logs/me/summary` | 오늘 + 7일 통계, 자세 점수, 자세 문제별 횟수 | ✅ |
| GET | `/api/study-logs/me/goal-status` | 목표 달성률, 연속 학습일, 12주 잔디 | ✅ |
| POST · GET | `/api/coach/reports` · `/api/coach/reports/latest` | AI 코치 리포트 생성 / 최근 리포트 | ✅ |
| GET | `/api/rankings/members` · `/studies` | 집중 시간 랭킹 (`period=DAY\|WEEK\|MONTH`) | - |
| POST | `/api/auth/password/forgot` · `/reset` | 비밀번호 재설정 메일 / 새 비밀번호 설정 | - |
| POST | `/api/members/me/consent` | 약관 동의 (소셜 가입·약관 개정 시) | ✅ |
| GET · POST · PUT · DELETE | `/api/subjects` · `/api/subjects/stats` · `/api/exams` | 과목, 과목별 통계, 시험 D-day | ✅ |
| GET · PUT · POST | `/api/exams/{id}/prep` · `/notebook` · `/mocks` | 시험 대비: 준비도·날짜별 계획 / 시험 범위 노트북 연결 / 모의고사 만들기 | ✅ |
| GET | `/api/studies/recommended` | 추천 스터디 + 추천 이유 | ✅ |
| POST · GET | `/api/studies/{id}/invite-code` · `/api/invites/{code}` · `/join` | 초대 코드 / 미리보기(비로그인) / 초대로 가입 | 미리보기 외 ✅ |
| GET · PUT | `/api/studies/{id}/board` · `/weekly-goal` | 스터디 진행 현황 / 주간 목표(스터디장) | ✅ |
| GET · POST | `/api/notifications` · `/unread-count` · `/read-all` | 알림 | ✅ |
| GET · POST | `/api/presence` · `/heartbeat` | 지금 공부 중인 사람 수 / 공부 중 신호 | 신호만 ✅ |
| POST | `/api/reports` | 글·스터디 신고 | ✅ |
| GET · POST | `/api/admin/stats` · `/reports` · `/reports/{id}/resolve` | 운영 지표 / 신고 처리 | 운영자 |
| GET | `/api/admin/product` | 제품 지표 (활성·퍼널·주별 재방문·기능별 사용) | 운영자 |
| GET · POST · PUT · DELETE | `/api/notebooks` · `/{id}` · `/{id}/sources/pdf` · `/{id}/sources/images` · `/{id}/sources/text` | AI 노트북, 자료 올리기(PDF·사진 1~10장·텍스트) | ✅ |
| GET · POST | `/api/push/config` · `/subscriptions` · `/subscriptions/remove` · `/test` | 푸시 공개키·구독 기기 수 / 이 브라우저 구독·해제 / 테스트 알림 | ✅ |
| GET · POST | `/api/planner` | 내 7일 학습 계획(오늘 진행률 포함) / 새로 짜기 | ✅ |
| GET · POST | `/api/notebooks/{id}/messages` · `/chunks/{chunkId}` | 자료에 질문하기(출처 포함) / 인용 원문 | ✅ |
| POST | `/api/quizzes/{id}/attempts/{attemptId}/questions/{questionId}/feedback` | 왜 틀렸을까? (오답 원인 분석 + 연습 문제) | ✅ |
| GET | `/api/notebooks/{id}/mastery` | 개념별 숙련도와 약한 개념 | ✅ |
| POST | `/api/notebooks/{id}/messages/stream` | 자료에 질문하기 — SSE 스트리밍 (`delta` 조각 → `done` 최종 답변) | ✅ |
| GET · POST | `/api/notebooks/{id}/guide` · `/quizzes` · `/flashcards` | 학습 가이드 / 문제집 / 카드 만들기 | ✅ |
| GET · POST | `/api/quizzes/{id}` · `/attempts` | 문제 풀기 / 채점·해설 (틀리면 오답 카드). 공유된 스터디의 멤버도 가능 | ✅ |
| GET · POST · DELETE | `/api/studies/{id}/quizzes` · `/{quizId}` | 스터디에 공유된 문제집 / 공유(내 문제집만) / 해제(공유자·스터디장) | ✅ |
| GET | `/api/studies/{id}/quizzes/{quizId}/leaderboard` · `/api/quizzes/{id}/shares` | 함께 푼 순위·문제별 정답률 / 공유할 수 있는 스터디 | ✅ |
| GET · POST | `/api/flashcards/due` · `/stats` · `/{id}/review` | 복습할 카드 / 현황 / SM-2 평가 | ✅ |
| GET | `/api/analytics/me` | 학습 분석: 시간대·요일·세션 길이·과목·자세 패턴, 5주 추이, 지난주 리포트, 인사이트 | ✅ |
| GET | `/api/game/me` · `/api/game/league?studyId=` | 내 레벨·배지·이번 주 요약(새 배지 저장·알림) / 주간 XP 리그(전체·스터디) | ✅ |
| GET · POST · DELETE | `/api/studies/{id}/challenges` · `/{challengeId}` | 스터디 챌린지 목록·멤버별 진행도 / 열기(스터디원) / 삭제(만든 사람·스터디장) | ✅ |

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

| 문서 | 내용 |
|---|---|
| [DEPLOY_AWS.md](docs/DEPLOY_AWS.md) | Lightsail 서버 생성, 비밀값, 자동 배포, 백업 |
| [OPERATIONS.md](docs/OPERATIONS.md) | 운영자 지정, 주간 점검, 신고 처리, 시스템 상태·지표(선택: Grafana), 비용, 확장할 때 바꿀 곳 |
| [EMAIL_AND_DOMAIN.md](docs/EMAIL_AND_DOMAIN.md) | Gmail 로 0원 메일 발송, 도메인 구매·DNS·전환 체크리스트, SPF/DKIM |
| [SOCIAL_LOGIN.md](docs/SOCIAL_LOGIN.md) | Google·Kakao 로그인 키 발급 |
| [AI_NOTEBOOK.md](docs/AI_NOTEBOOK.md) | AI 노트북 구조(RAG·검증·오프라인 대체), 비용 한도, 프롬프트, 한계와 다음 단계 |
| [ARCHITECTURE.md](docs/ARCHITECTURE.md) | 구성·배포도, 모듈 지도, SSE·푸시·게임/분석 흐름, 설계 결정(ADR) 13개, 커지면 바꿀 곳 |
| [SECURITY.md](docs/SECURITY.md) | OWASP Top 10 대응표, CSP·HSTS 헤더, 자동 보안 점검, 받아들인 위험, 점검 체크리스트 |
| [PRODUCT_METRICS.md](docs/PRODUCT_METRICS.md) | 제품 지표: 무엇을 어떻게 모으나, DAU·퍼널·재방문 정의, 읽는 법 |
| [PERFORMANCE.md](docs/PERFORMANCE.md) | 대용량 데이터 랭킹 성능 측정, 로그인 사용자 여정 부하 테스트(k6, 100 VU), **처리 한계 측정(계단식 100→800 VU, JFR 프로파일링)** |

### 테스트

```bash
(cd backend && ./gradlew test)     # 통합(MockMvc + H2 + Flyway) + 단위 + Testcontainers(MySQL, Docker 필요) — 118개
(cd backend && ./gradlew perfTest) # 대용량 성능 측정 (MySQL 에 기록 60만 건, Docker 필요) → build/perf/RESULTS.md
(cd frontend && npm test)          # 자세 판정 규칙 등 단위 테스트 — 55개
(cd frontend && npm run test:e2e)  # Playwright E2E (프로덕션 빌드 + API mock) — 28개
```

GitHub Actions 가 push / PR 마다 백엔드 테스트와 프론트엔드 lint · 단위 테스트 · build · E2E 를 실행하고, 통과하면 Lightsail 에 자동 배포합니다.
랭킹 관련 코드나 마이그레이션이 바뀌면 **Performance** 워크플로가 따로 돌아 측정 결과를 Summary 에 남깁니다.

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
│     ├─ auth/password/         # 비밀번호 재설정 (해시 토큰, 메일)
│     ├─ subject/               # 과목·시험 D-day
│     ├─ study/board/           # 스터디 주간 목표·진행 현황
│     ├─ notification/          # 앱 안 알림 (도메인 이벤트 구독)
│     ├─ presence/              # 지금 공부 중 (heartbeat)
│     ├─ together/              # 함께 집중: 공용 뽀모도로 계산, SSE 방(접속·자리 비움)
│     ├─ examprep/              # 시험 대비: 준비도·모의고사·간격 반복 계획 (순수 함수)
│     ├─ report/  admin/        # 신고, 운영자 지표·신고 처리
│     ├─ ai/                    # Gemini 클라이언트, 하루 AI 사용량 한도
│     ├─ notebook/              # AI 노트북: 자료·청크·BM25·질문(RAG)·학습 가이드·오프라인 생성
│     ├─ quiz/  flashcard/      # 문제집 생성·검증·채점, SM-2 간격 반복·오답 카드
│     ├─ loadtest/              # 대량 데이터 생성기 (JDBC 배치)
│     └─ video/                 # LiveKit 입장 토큰
│  └─ src/main/resources/db/migration/   # Flyway
├─ frontend/                    # React + TypeScript
│  └─ src/
│     ├─ api/                   # axios 클라이언트, TanStack Query 쿼리/뮤테이션
│     ├─ features/posture/      # MediaPipe 자세 인식, 관절 오버레이, 자세 리포트 (+ 단위 테스트)
│     ├─ features/focus/        # 집중 타이머, 휴식 알림, 기록 저장
│     ├─ features/goal/ coach/ room/  # 목표·잔디, AI 코치 카드, 화상방 채팅·상태 공유
│     ├─ features/subject/ board/ recommend/ notification/ presence/ report/
│     ├─ features/notebook/     # 자료·채팅(출처 칩)·스튜디오(가이드·문제집·카드)
│     ├─ pages/  components/  stores/
│  └─ e2e/                      # Playwright E2E
├─ deploy/                     # 운영 compose, Caddy, LiveKit 설정, 백업 스크립트
├─ docs/                       # AWS 배포, 소셜 로그인, 메일·도메인, 성능 측정, k6 스크립트
├─ docker-compose.yml
└─ .github/workflows/          # ci.yml, deploy.yml, perf.yml
```

## 원본 팀 프로젝트

- 원본 저장소: [springboot_team4](https://github.com/2023Capstone-Team4/springboot_team4) · [react_team4](https://github.com/2023Capstone-Team4/react_team4) · [openpose_team4](https://github.com/2023Capstone-Team4/openpose_team4)
- 원본에서 제 역할: 백엔드 (Spring Boot API, DB 설계) 
- 이 저장소: 위 프로젝트를 바탕으로 기획을 유지한 채 전체 코드를 새로 작성
