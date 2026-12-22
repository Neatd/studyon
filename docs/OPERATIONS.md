# 운영 가이드 (혼자 운영할 때)

서비스를 띄운 뒤에 할 일을 모았어요. 서버 접속은 Lightsail 콘솔의 **브라우저 SSH** 를 쓰면 돼요.

## 1. 처음 한 번

| 할 일 | 방법 |
|---|---|
| 운영자 지정 | `/opt/studyon/.env` 에 `ADMIN_EMAILS=내이메일` 을 추가하고 `docker compose -f docker-compose.prod.yml up -d backend` 를 실행해요. 그 이메일로 로그인하면 헤더에 **운영** 메뉴가 보여요. |
| 약관 | 운영자·연락처는 `frontend/src/pages/legal/legalContent.ts` 의 `OPERATOR`, `CONTACT` 에 있어요. 약관 내용을 바꾸면 `EFFECTIVE_DATE` 와 백엔드 `Terms.CURRENT_VERSION` 을 함께 올려요. 그러면 기존 회원에게 다시 동의를 받아요. |
| 메일 켜기 (선택) | Gmail 앱 비밀번호로 0원에 쓸 수 있어요. 방법은 [EMAIL_AND_DOMAIN.md](EMAIL_AND_DOMAIN.md) 에 있어요. 메일을 켜지 않으면 비밀번호 재설정 링크가 서버 로그에만 남아요. |
| 백업 켜기 | [DEPLOY_AWS.md](DEPLOY_AWS.md) 5장의 crontab 한 줄을 등록해요. 매일 04:30 에 백업하고 최근 7개를 보관해요. |
| 데모 데이터 | 실제 사용자를 받을 때 `DEMO_DATA=false` 로 바꾸면 데모 계정과 스터디가 더는 새로 만들어지지 않아요. 이미 만들어진 데이터는 그대로 남아요. |

### 웹 푸시 (설정 없이 동작)

- VAPID 키는 서버가 처음 한 번 만들어 DB(`app_settings`)에 저장하므로 따로 할 일이 없습니다. 키를 직접 정하고 싶으면 `.env` 에 `VAPID_PUBLIC_KEY`·`VAPID_PRIVATE_KEY`(base64url) 를 넣되, **한 번 정하면 바꾸지 마세요** — 바꾸면 기존 구독이 모두 무효가 됩니다.
- `VAPID_SUBJECT` 는 푸시 서비스가 문제 시 연락할 주소입니다(`mailto:운영자메일`). 운영 메일이 생기면 바꿔 주세요.
- 저녁 9시(한국 시간) 리마인더 결과는 로그의 `study_reminder members=… delivered=…` 로 확인합니다.

## 2. 매주 10분 점검

1. **운영 화면 (`/admin`)**
   - 처리할 신고가 있으면 내용을 보고 **숨기기** 나 **문제없음** 을 눌러요. 같은 대상에 들어온 신고는 한꺼번에 처리돼요.
   - 서로 다른 3명이 신고한 대상은 이미 자동으로 숨겨져 있어요. 문제가 없으면 **문제없음** 을 눌러 다시 보이게 해요.
   - 주간 활성 비율(주간 활성 ÷ 전체 회원)과 "오늘 공부한 사람" 추이를 봐요. 가입은 늘었는데 공부한 사람이 그대로라면, 온보딩이나 추천을 손볼 때라는 신호예요.
   - **제품 지표**에서 가입 퍼널(가입 → 첫 집중 → 다시 옴 → 2주차)과 주별 재방문표의 "1주 뒤" 칸을 지난주와 비교해요. 크게 떨어진 단계가 다음에 손볼 곳이에요 → [읽는 법](PRODUCT_METRICS.md#3-어떻게-읽나)
2. **GitHub Actions**: CI, Deploy, Performance 가 모두 초록색인지 확인해요.
3. **서버 상태**
   ```bash
   cd /opt/studyon
   docker compose -f docker-compose.prod.yml ps            # 컨테이너가 모두 Up 인지
   df -h /                                                  # 디스크 여유 공간 (80% 넘으면 오래된 백업이나 이미지 정리)
   ls -lh backups | tail -3                                 # 최근 백업이 있는지
   docker compose -f docker-compose.prod.yml logs --since 24h backend | grep -c '"ERROR"'   # 하루 오류 로그 수 (대략)
   ```

## 3. 문의가 왔을 때

- 모든 API 응답에는 `X-Request-Id` 헤더가 붙어요. 사용자가 화면 오류를 알려주면, 개발자 도구에서 이 값을 받아 아래처럼 해당 요청의 로그를 찾을 수 있어요.
  ```bash
  docker compose -f docker-compose.prod.yml logs backend | grep '<requestId>'
  ```
- 비밀번호 재설정 메일이 안 온다는 문의라면 먼저 `logs backend | grep 메일` 로 발송 여부를 확인해요. 메일을 설정하지 않았다면 로그에 남은 링크를 직접 전달해도 돼요.

## 장애 알림 · 배포 · 백업 리허설

| 무엇 | 어떻게 동작 | 운영자가 할 일 |
|---|---|---|
| 장애 알림 | 1분마다 최근 5분 지표를 확인. 5xx(5건 이상·5% 이상), 300ms 응답 비율 90% 미만(요청 50건 이상), DB 커넥션 대기 5분 중 3분, 힙 90% 3분 연속, 로그인 실패 5분 50건 이상이면 🚨 알림 | `ADMIN_EMAILS` 계정으로 로그인해 두고 웹 푸시를 켜 두면 휴대폰으로 와요. 메일도 받으려면 `MAIL_*` 설정 |
| 같은 장애 반복 | 처음 1번, 계속되면 1시간마다 1번, 풀리면 ✅ 해소 1번 | 알림의 링크(운영 → 시스템 상태)에서 원인 API 확인 |
| 배포 중 | 백엔드가 재시작하는 동안 Caddy 가 API 요청을 최대 90초 붙잡았다가 새 백엔드로 넘김 | 없음. 배포가 90초 넘게 걸리면(마이그레이션이 길 때) 그 사이 요청은 실패할 수 있어요 |
| 백업 복원 리허설 | 매주 월요일 04:47 Actions → **Backup verify** 가 최근 백업을 임시 MySQL 에 복원해 테이블 수·스키마 버전을 운영과 비교 | 실패 메일이 오면 실행 화면의 로그 확인. 직접: `bash /opt/studyon/verify-backup.sh` |

## 4. 지표 (Prometheus)

**가장 쉬운 방법: 운영 → 시스템 상태.** 앱이 1분마다 지표를 찍어 최근 24시간을 보여줘요 (별도 서버 없음).

| 보는 곳 | 정상 | 손볼 때 |
|---|---|---|
| 300ms 안에 응답 (AI 스트리밍 제외) | 95% 이상 (초록) | 90% 아래면 엔드포인트 표의 위쪽부터 |
| 5xx 오류 | 0건 | 늘면 같은 시각의 백엔드 로그(`X-Request-Id`)를 확인 |
| 힙 · CPU | 힙이 톱니 모양으로 오르내림 | 계속 오르기만 하면 메모리 누수 의심 |
| DB 커넥션 대기 | 0 | 대기가 생기면 느린 쿼리가 커넥션을 오래 잡고 있음 |
| 캐시 적중률 (rankings·league) | 80% 이상 | 낮으면 캐시 키가 너무 잘게 나뉜 것 |

원본 지표는 `/actuator/prometheus` 에 있고, 외부에서는 막혀 있어요. 서버 안에서 다음처럼 확인해요.

```bash
docker compose -f docker-compose.prod.yml exec backend wget -qO- localhost:8080/actuator/prometheus | grep studyon_
```

| 지표 | 의미 |
|---|---|
| `studyon_presence_studying` | 지금 집중 타이머를 켠 사람 수 |
| `studyon_study_logs_recorded_total` · `studyon_study_logs_posture_score` | 저장된 학습 기록 수 · 자세 점수 분포 |
| `studyon_auth_login_total{result}` · `studyon_ratelimit_rejected_total` | 로그인 성공/실패 · 요청 제한에 걸린 횟수 |
| `studyon_reports_total{type,reason}` | 신고 접수 수 |
| `studyon_mail_total{result}` | 메일 발송(sent) · 실패(failure) · 로그 대체(logged) |
| `studyon_coach_generate_seconds` | AI 코치 응답 시간 (AI/RULE 별) |
| `studyon_ai_call_seconds{feature,outcome}` · `studyon_quiz_generated_total{by}` | AI 노트북 호출 시간·실패, 문제집이 AI/오프라인 중 무엇으로 만들어졌는지 |
| `http_server_requests_seconds_bucket{le="0.3"}` | 300ms 안에 끝난 요청 수 (응답 시간 목표, SLO) |
| `cache_gets_total{cache,result}` | 랭킹·리그 캐시 적중/실패 |

### Grafana 로 보기 (선택)

서버 메모리가 넉넉하면(4GB 이상 권장) Prometheus + Grafana 를 같이 띄울 수 있어요. 대시보드(15개 패널)는 자동으로 등록돼요.

```bash
cd /opt/studyon
echo "GRAFANA_ADMIN_PASSWORD=$(openssl rand -hex 16)" >> .env   # 한 번만
docker compose --env-file .env -f docker-compose.prod.yml -f docker-compose.monitoring.yml up -d
# 내 컴퓨터에서 (Grafana 는 서버 안에서만 열려 있음)
ssh -L 3001:127.0.0.1:3001 ubuntu@<서버 IP>     # → http://localhost:3001 (admin / 위 비밀번호)
```

끌 때는 `docker compose -f docker-compose.prod.yml -f docker-compose.monitoring.yml stop prometheus grafana`.

## 5. 비용 (예산 0원 기준)

- 지금 구성(Lightsail 2GB + 고정 IP)은 **AWS 크레딧이 남아 있는 동안 0원**이에요. 크레딧이 끝나면 월 약 12달러가 나가요.
- 크레딧이 끝나기 한 달 전에 셋 중 하나를 정해요.
  1. **계속 운영**: 그대로 두고 결제해요. 사용자가 적다면 1GB 플랜(월 약 7달러)으로 내리는 것도 방법이에요. 화상 서버(LiveKit)는 메모리를 많이 쓰니 먼저 테스트해 보세요.
  2. **잠시 멈춤**: `backup.sh` 로 백업을 받고, 백업 파일을 내 컴퓨터로 내려받아요. 그다음 Lightsail 에서 인스턴스와 고정 IP 를 **둘 다** 삭제해요. 고정 IP 는 인스턴스에서 떼어 두기만 해도 요금이 나가요.
  3. **포트폴리오용으로만 유지**: 데모 영상과 스크린샷을 README 에 남기고 2번처럼 정리해요.
- 도메인을 사면 연 1~2만 원이 들고, 메일은 무료 한도 안에서 0원이에요 ([EMAIL_AND_DOMAIN.md](EMAIL_AND_DOMAIN.md)).

## 6. 사용자가 많아지면 바꿀 곳

지금은 서버 1대에 맞춘 선택을 했어요. 서버를 늘릴 때 바꿀 곳은 아래와 같아요.

| 지금 (서버 1대) | 늘릴 때 |
|---|---|
| 요청 수 제한 · "지금 공부 중" · 랭킹 캐시가 서버 메모리에 있음 | Redis 로 옮겨요 (각각 `RateLimiter`, `PresenceService`, `spring.cache.type=redis`). |
| 알림을 30초마다 폴링 | SSE 나 Web Push 로 바꿔요. 알림을 만드는 쪽은 이벤트를 쓰고 있어서 고칠 필요가 없어요. |
| MySQL 을 같은 서버의 컨테이너로 운영 | Lightsail 관리형 DB 나 RDS 로 옮겨요. 접속 정보는 `.env` 의 `DB_URL` 만 바꾸면 돼요. |
| 운영자를 `ADMIN_EMAILS` 로 지정 | `members.role` 컬럼과 권한별 메뉴로 바꿔요. |
