# 보안

무엇을 지키는지(위협), 코드에서 어떻게 막았는지, 무엇으로 계속 확인하는지를 정리했습니다.

- [1. OWASP Top 10 대응표](#1-owasp-top-10-2021-대응표)
- [2. 응답 헤더](#2-응답-헤더)
- [3. 자동 점검](#3-자동-점검-githubworkflowssecurityyml)
- [4. 비밀 값 관리](#4-비밀-값-관리)
- [5. 알고 받아들인 위험](#5-알고-받아들인-위험)
- [6. 점검 체크리스트 (배포 전·분기마다)](#6-점검-체크리스트)

## 1. OWASP Top 10 (2021) 대응표

| 항목 | 이 서비스에서의 위험 | 대응 (코드 위치) | 확인 방법 |
|---|---|---|---|
| **A01 접근 제어** | 남의 노트북·문제집·스터디 자료 열람(IDOR) | 모든 조회가 `memberId` 를 조건에 포함, 스터디는 `StudyAccess.requireMember/requireLeader`, 공유 문제집은 공유된 스터디 멤버만. 남의 자원은 **404**(존재 여부도 숨김) | 통합 테스트: "다른 사람" 계정으로 404·403 확인 (NotebookApiTest, StudyQuizApiTest, GameApiTest 등) |
| | 운영자 기능 | `AdminPolicy.requireAdmin` (환경 변수 `ADMIN_EMAILS` 만) | ReportAdminApiTest, AdminSystemApiTest |
| **A02 암호화 실패** | 토큰·비밀번호 유출 | 비밀번호 BCrypt(DelegatingPasswordEncoder), refresh·재설정 토큰은 **SHA-256 해시만 저장**, HTTPS 강제(HSTS), refresh 쿠키 `Secure` | AuthApiTest |
| **A03 인젝션** | SQL, XSS | JPA/JPQL 파라미터 바인딩만 사용(문자열 이어 붙인 쿼리 없음), React 가 모든 출력을 이스케이프(`dangerouslySetInnerHTML` 없음), CSP 로 외부 스크립트 차단 | CodeQL `security-extended` |
| | AI 프롬프트 인젝션 | AI 는 **그 사람 자신의 자료**만 근거로 답함(남의 데이터에 접근할 도구 없음), 출력 JSON 은 형식·길이 검증 후 저장, 인용 번호는 실제 청크인지 확인 | QuizParserTest, NotebookApiTest |
| **A04 안전하지 않은 설계** | 랭킹·XP 조작 | 학습 기록은 서버가 시간을 검증(미래·24시간 초과·세션보다 긴 집중 시간 거부), XP·리그는 서버 기록에서 계산 | StudyLogApiTest |
| | 무차별 대입·도배 | 요청 제한: 로그인·가입 IP 당 분당 10회, API 300회 (`RateLimitFilter`), 신고 3건이면 자동 숨김 | AuthApiTest |
| **A05 잘못된 설정** | 운영 엔드포인트 노출 | `/actuator` 는 Caddy 에서 404, 노출 항목도 health·prometheus 만. prometheus 는 토큰 없이 열려 있지만 백엔드 포트가 docker 내부에만 있고(`expose`) Nginx 는 `/api` 만 넘김 | 운영에서 `/actuator/prometheus` → 404 확인 |
| | 헤더·컨테이너 설정 | [응답 헤더](#2-응답-헤더), 백엔드 컨테이너는 비루트(uid 1001) | Trivy config, ZAP baseline |
| **A06 취약한 구성 요소** | 알려진 취약점이 있는 라이브러리 | Dependabot(주간 업데이트 + 보안 경고), Gradle 의존성 그래프 제출, `npm audit --omit=dev` high 이상이면 CI 실패 | `security.yml` |
| **A07 인증 실패** | 토큰 탈취·재사용 | Access 15분, Refresh 14일 + **회전**(쓰면 폐기·재발급), refresh 는 HttpOnly · SameSite=Lax · Path=/api/auth 쿠키(JS 로 못 읽음), 비밀번호 변경 시 모든 refresh 폐기. **쓴 refresh 가 1분 뒤 다시 오면 탈취로 보고 그 기기 로그아웃 + 알림** | AuthApiTest, AccountSecurityApiTest |
| **A07 인증 실패** | 비밀번호 유출 | **2단계 인증(TOTP, RFC 6238)**: 비밀번호가 맞으면 5분짜리 일회용 challenge 만 주고 토큰은 코드 확인 뒤. 코드 재사용 막음, 5번 틀리면 처음부터, 복구 코드 10개(해시 저장, 한 번만). 새 기기 로그인·2단계 인증 변경은 알림 + 메일 | TotpTest, AccountSecurityApiTest |
| **A07 인증 실패** | 잃어버린 기기 | 내 정보 → 보안에서 **로그인한 기기 목록**(브라우저·OS·가린 IP)과 기기별 로그아웃. 로그아웃시킨 기기의 Access Token 도 그 자리에서 거절(`sid` 클레임 + 폐기 목록) | AccountSecurityApiTest |
| | 비밀번호 재설정 | 토큰 30분, 1회용, 해시 저장, 가입 여부를 알려주지 않는 같은 응답 | PasswordResetTest |
| **A08 무결성** | CI/CD 공급망 | 배포는 CI 통과 커밋만, 이미지는 GHCR, 액션은 버전 고정, Dependabot 이 액션도 갱신 | — |
| | 업로드 파일 | PDF 는 확장자·Content-Type 이 아니라 **파일 서명(`%PDF`)**으로 확인, 15MB 제한 | NotebookApiTest |
| **A09 로깅·모니터링** | 공격·장애를 모름 | JSON 로그 + `X-Request-Id`, 로그인 실패·요청 제한 거부 지표, 운영 → 시스템 상태(5xx·응답 목표), 비밀번호·토큰은 로그에 남기지 않음 | 운영 화면 |
| **A10 SSRF** | 웹 푸시 구독 주소로 내부망 호출 | 구독 주소는 **알려진 푸시 서비스 도메인만** 허용(FCM·Mozilla·Apple·Windows, `PushEndpoints`), HTTPS 만 | PushRulesTest |

## 2. 응답 헤더

Nginx 가 모든 응답에 붙입니다 (`frontend/nginx/security-headers.conf.template`).

| 헤더 | 값 | 이유 |
|---|---|---|
| Content-Security-Policy | `default-src 'self'`, 스크립트는 자기 출처 + MediaPipe CDN, `'wasm-unsafe-eval'`(WASM 만, `eval` 은 금지), `object-src 'none'`, `frame-ancestors 'none'` | XSS 가 생겨도 외부 스크립트를 불러오거나 데이터를 아무 데나 보내지 못하게 |
| Strict-Transport-Security | `max-age=31536000; includeSubDomains` | HTTP 로 내려가는 공격 차단 |
| X-Frame-Options | `DENY` | 클릭재킹 (CSP frame-ancestors 를 모르는 옛 브라우저용) |
| X-Content-Type-Options | `nosniff` | 업로드·응답을 다른 형식으로 해석하지 않게 |
| Referrer-Policy | `strict-origin-when-cross-origin` | 다른 사이트로 주소 전체가 새지 않게 |
| Cross-Origin-Opener-Policy | `same-origin` | 다른 창에서 `window.opener` 로 접근 차단 |
| Permissions-Policy | 카메라·마이크는 자기 출처만, 위치·결제·USB 차단 | 쓰지 않는 기능은 꺼 둔다 |

CSP 에서 허용한 외부 출처는 **두 곳뿐**입니다: MediaPipe WASM(`cdn.jsdelivr.net`), 자세 모델(`storage.googleapis.com`).
화상 서버 주소(`wss://livekit.<도메인>`)는 배포마다 달라 컨테이너 환경 변수 `CSP_CONNECT_EXTRA` 로 넣습니다.
바꿀 때는 빌드한 화면을 이 헤더로 띄워 콘솔에 CSP 위반이 없는지 확인합니다 (대시보드·리그·분석·노트북·플래너·스터디·집중 모드).

## 3. 자동 점검 (`.github/workflows/security.yml`)

| 작업 | 언제 | 실패 조건 |
|---|---|---|
| CodeQL (Java·TypeScript, `security-extended`) | push · PR · 매주 월요일 | 결과는 Security 탭에 경고로 |
| gitleaks (커밋 기록 전체) | push · PR · 매주 | 비밀 값 발견 시 실패 (테스트 전용 가짜 값만 `.gitleaks.toml` 에서 제외) |
| npm audit (운영 의존성) | push · PR · 매주 | high 이상이면 실패 |
| Gradle 의존성 그래프 → Dependabot | push · 매주 | 취약 버전이면 Security 탭 경고 + 자동 PR |
| Trivy config (Dockerfile · compose) | push · PR · 매주 | HIGH 이상을 Security 탭에 |
| OWASP ZAP baseline (운영 주소) | 수동 실행 | 보고서만 (공격 요청 없이 응답만 살펴보는 수동적 스캔) |

ZAP 은 **내 서비스에만** 돌립니다: Actions → Security → Run workflow → 대상 주소.

## 4. 비밀 값 관리

- 저장소에는 비밀 값이 없습니다. 서버 `/opt/studyon/.env`(권한 600)와 GitHub Secrets 에만 둡니다.
- `.env*` 는 `.gitignore`·`.dockerignore` 로 제외, 예시는 `deploy/server-env.example`(빈 값).
- JWT·LiveKit 비밀은 32바이트 이상 무작위 값. VAPID 키는 비워 두면 서버가 처음 한 번 만들어 DB 에 저장합니다.
- 테스트용 값(`application-test.yml`, 웹 푸시 RFC 8291 예제 키)은 **운영에서 쓰이지 않는** 공개된 값입니다.
- 원본 팀 프로젝트 저장소에는 RDS 비밀번호가 커밋된 적이 있어, 그 값은 폐기(교체)하는 것을 전제로 합니다.

### 계정 보안 흐름

```
비밀번호 로그인 ─┬─ 2단계 인증 꺼짐 → Access + Refresh(쿠키) 발급, 기기(sessionId) 하나 생성
                 └─ 켜짐 → { twoFactorRequired, challenge(5분) } 만 → POST /api/auth/2fa {challenge, code} → 발급
소셜 로그인       → 켜져 있으면 /oauth/callback#challenge=… 로 보내 같은 2단계 화면 (주소창에서 바로 지움)
토큰 갱신         → 같은 sessionId 로 회전. 쓴 토큰은 하루 보관해 재사용을 알아챔 (1분 안은 여러 탭의 동시 갱신으로 보고 거절만)
기기 로그아웃     → 그 sessionId 의 refresh 삭제 + sid 를 폐기 목록(Access 수명 동안)에 → 다음 요청부터 401
```

- TOTP 비밀값은 서버 비밀(JWT 비밀)에서 만든 키로 **AES-GCM 암호화**해 저장합니다. 인증 앱 주소(QR)는 켜는 순간 한 번만 보여 줍니다.
- 복구 코드는 SHA-256 해시만 저장하고, 대시·대소문자는 무시합니다. 혼동되는 글자(0·o·1·l·i)는 쓰지 않습니다.
- IP 는 화면에 `1.2.*.*` 처럼 앞 두 자리만 보여 줍니다.

## 5. 알고 받아들인 위험

| 위험 | 왜 받아들였나 | 바꿀 조건 |
|---|---|---|
| CSP `style-src 'unsafe-inline'` | React 의 `style` 속성·토스트 라이브러리가 필요. 스크립트 실행이 아니라 영향이 작음 | 스타일을 모두 클래스로 옮기면 제거 |
| Access Token 을 메모리(JS)에 보관 | XSS 가 나면 15분짜리 토큰이 노출될 수 있음. 대신 refresh 는 HttpOnly 라 장기 탈취는 불가, CSP 로 XSS 표면을 줄임 | BFF(서버 세션) 구조로 바꿀 때 |
| 요청 제한이 IP 기준 · 메모리 | 같은 와이파이의 여러 사람이 한도를 나눠 씀, 서버 재시작 시 초기화 | 서버 여러 대 → Redis, 로그인 실패는 계정 기준 추가 |
| 프론트 Nginx 마스터 프로세스가 root | 공식 이미지 기본값(작업 프로세스는 nginx 사용자), 외부에 직접 노출되지 않음(앞단 Caddy) | 비루트 이미지로 바꿀 때 포트·권한 함께 검증 |
| 브라우저 푸시 본문에 알림 제목·내용 포함 | 푸시 서비스는 암호화된 본문만 봄(RFC 8291) | — |
| 로그인 challenge·로그아웃시킨 기기 목록이 **메모리** | 서버 1대. 재시작하면 2단계 로그인 중인 사람은 비밀번호부터 다시, 폐기 목록이 사라져도 Access 는 최대 15분 뒤 만료되고 refresh 는 DB 에서 이미 지워짐 | 서버 여러 대 → Redis (ADR 14) |
| TOTP 암호화 키가 JWT 비밀에서 나옴 | 비밀 값을 하나 더 늘리지 않음 | JWT 비밀을 바꾸면 2단계 인증 사용자는 다시 등록해야 함 → 바꿀 때는 `TOTP_KEY` 를 따로 두고 이전 키로 풀어 다시 암호화 |
| 오프라인용으로 내 프로필과 못 보낸 집중 기록을 **localStorage** 에 둠 | 토큰은 두지 않음(오프라인에서는 서버 요청 없음). 같은 기기의 다른 사람이 볼 수 있는 정도의 정보(닉네임·이메일·관심사, 집중 시간) | 로그아웃·로그인 만료 시 프로필은 지움. 보관 기록은 주인이 로그인할 때만 올라감 |
| 2단계 인증은 선택 | 학습 서비스라 강제하면 가입 장벽 | 운영자 계정은 켜 두기 (체크리스트) |

## 6. 점검 체크리스트

배포 전·분기마다 10분.

- [ ] Security 탭: CodeQL·Dependabot·Trivy 새 경고 없음 (있으면 이슈로)
- [ ] `curl -sI https://<도메인>` 에 CSP·HSTS 가 보임, `https://<도메인>/actuator/prometheus` 는 404
- [ ] 운영 → 시스템 상태: 로그인 실패·요청 제한 거부가 평소보다 많지 않음
- [ ] `.env` 권한 600, 백업 파일이 최근 7개 있음
- [ ] 운영자 이메일(`ADMIN_EMAILS`)이 지금 운영자만, 운영자 계정은 2단계 인증이 켜져 있음 (내 정보 → 보안)
- [ ] (분기) ZAP baseline 실행, 보고서 확인
