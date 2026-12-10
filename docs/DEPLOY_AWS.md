# AWS 배포 가이드: Lightsail 2GB 한 대

## 한눈에 보기

```text
사용자 ──HTTPS──▶ AWS Lightsail 서버 1대 (Ubuntu, Docker)
                   ├── caddy    : 443, HTTPS 인증서 자동 발급
                   │     ├── <DOMAIN>          → frontend (nginx) → /api → backend
                   │     └── livekit.<DOMAIN>  → livekit (화상 시그널링)
                   ├── frontend : React 빌드 결과 + nginx (GHCR 이미지)
                   ├── backend  : Spring Boot (GHCR 이미지)
                   ├── mysql    : MySQL 8.4 (외부 비공개, 매일 백업)
                   └── livekit  : WebRTC 영상 (7881/tcp, 7882/udp)

개발자 ──git push main──▶ GitHub Actions: CI(테스트) → 이미지 2개 빌드·푸시 → SSH로 서버 재시작 → 헬스 체크
```

- **HTTPS가 필수입니다.** 브라우저는 HTTPS 주소에서만 카메라 사용을 허용합니다. Caddy가 인증서를 자동으로 받습니다.
- 자세 인식은 브라우저에서 하므로 서버에 GPU가 필요 없습니다.

## 비용

| 구성 | 월 요금 | 비고 |
|---|---|---|
| 소리옷 서버 (기존) | 12달러 | 이미 운영 중 |
| **StudyOn 서버 (신규 2GB)** | **12달러** | 같은 크레딧에서 차감 |
| 합계 | 24달러 | 크레딧 100달러면 약 4개월, 200달러면 6개월 내내 0원 |

두 서버를 6개월 내내 무료로 쓰려면 **추가 크레딧 100달러**를 받아 두세요(Billing → Credits의 과제: Budgets, EC2, RDS, Lambda, Bedrock 각 20달러). EC2·RDS 과제는 만들고 **바로 삭제**해야 크레딧이 계속 빠지지 않습니다.

---

## 1. Lightsail 서버 만들기
Lightsail 콘솔 → **인스턴스 생성**
- 위치: 소리옷과 같은 리전 (서울 권장)
- 블루프린트: **Linux/Unix → OS 전용 → Ubuntu 24.04 LTS**
- SSH 키: 소리옷 때 받은 **기본 키를 그대로** 사용 (같은 리전이면 같은 키)
- 플랜: **듀얼 스택, 2GB 메모리 (월 12달러)**
- 이름: `studyon`

생성 후 설정:
1. **네트워킹 탭 → 고정 IP 생성 → `studyon` 인스턴스에 연결**
2. **네트워킹 탭 → IPv4 방화벽에 규칙 3개 추가** (SSH 22, HTTP 80은 기본으로 열려 있음)

| 애플리케이션 | 프로토콜 | 포트 | 용도 |
|---|---|---|---|
| HTTPS | TCP | 443 | 웹사이트 |
| 사용자 지정 | TCP | 7881 | 화상 영상 (TCP 대체 경로) |
| 사용자 지정 | **UDP** | 7882 | 화상 영상 |

> 7882를 **UDP**로 열지 않으면 화상방에 들어가도 서로의 영상이 안 보입니다.

## 2. 서버 초기 설정 (한 번만)
```sh
ssh -i ~/Downloads/LightsailDefaultKey-ap-northeast-2.pem ubuntu@<고정 IP>
```
서버 안에서 **한 줄씩** 실행합니다.
```sh
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker ubuntu && newgrp docker
```
```sh
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```
```sh
sudo mkdir -p /opt/studyon && sudo chown ubuntu:ubuntu /opt/studyon
```

### 비밀값 파일 만들기
아래를 그대로 붙여넣되, **첫 줄의 IP만 내 고정 IP로** 바꾸세요(점을 대시로, 꺾쇠괄호 없이).
```sh
cat > /opt/studyon/.env <<EOF
DOMAIN=13-125-10-7.sslip.io
DB_PASSWORD=$(openssl rand -hex 16)
DB_ROOT_PASSWORD=$(openssl rand -hex 16)
JWT_SECRET=$(openssl rand -base64 48 | tr -d '\n')
LIVEKIT_API_KEY=studyon
LIVEKIT_API_SECRET=$(openssl rand -hex 32)
EOF
chmod 600 /opt/studyon/.env
cat /opt/studyon/.env
```
- `DOMAIN`: 도메인이 없으면 고정 IP의 점(.)을 대시(-)로 바꾼 `sslip.io` 주소를 씁니다. `livekit.13-125-10-7.sslip.io`도 자동으로 같은 서버를 가리킵니다.
- 도메인이 있다면 DNS에 `@`와 `livekit` 두 개의 A 레코드를 고정 IP로 연결하세요.

## 3. GitHub Actions 비밀값 등록 → 첫 배포
GitHub `studyon` 저장소 → **Settings → Secrets and variables → Actions → New repository secret**

| 이름 | 값 |
|---|---|
| `SERVER_HOST` | StudyOn 서버의 고정 IP (소리옷 IP 아님!) |
| `SERVER_USER` | `ubuntu` |
| `SERVER_SSH_KEY` | `.pem` 파일 내용 전체 (`-----BEGIN` ~ `END-----` 포함) |

맥에서 키 내용을 복사하는 명령: `pbcopy < ~/Downloads/LightsailDefaultKey-ap-northeast-2.pem`

그다음 **Actions → Deploy to AWS Lightsail → Run workflow**를 누르거나 `main`에 푸시합니다.
첫 배포는 이미지 빌드 때문에 5~10분 걸립니다.

## 4. 확인
1. `https://<DOMAIN>` 접속 → 회원가입 → 로그인
2. 스터디 만들기 → **화상 스터디 입장** → 카메라 허용 → 내 영상이 보이면 성공
3. 다른 기기(휴대폰 등)에서 다른 계정으로 같은 스터디에 가입·입장해서 **서로 영상이 보이는지** 확인
4. 집중 모드에서 타이머를 30초 이상 돌리고 저장 → 홈 통계에 반영되는지 확인

> 운영 서버에도 데모 계정(demo@studyon.dev / password1234)과 스터디, 학습 기록이 자동으로 만들어집니다. 끄려면 서버 `.env` 에 `DEMO_DATA=false` 를 추가하세요.

### (선택) AI 학습 코치 켜기
서버 `.env` 에 Gemini 키를 추가하고 백엔드를 다시 띄우면 코치 리포트가 Gemini 로 생성됩니다. 키가 없으면 규칙 기반 분석으로 동작합니다.
```sh
echo "GEMINI_API_KEY=여기에_키" >> /opt/studyon/.env
cd /opt/studyon && docker compose -f docker-compose.prod.yml up -d backend
```

## 5. 백업 켜기 (한 번만)
```sh
(crontab -l 2>/dev/null; echo "30 4 * * * /opt/studyon/backup.sh >> /opt/studyon/backups/cron.log 2>&1") | crontab -
/opt/studyon/backup.sh     # 지금 한 번 테스트
```

## 6. 운영 명령어 (서버 안에서)
```sh
cd /opt/studyon
docker compose -f docker-compose.prod.yml ps                 # 상태
docker compose -f docker-compose.prod.yml logs -f backend    # 백엔드 로그
docker compose -f docker-compose.prod.yml logs --tail=50 caddy livekit
free -h && docker stats --no-stream                          # 메모리
docker compose -f docker-compose.prod.yml exec backend wget -qO- localhost:8080/actuator/health
```

### 모니터링 (서버 안에서만 접근)
```sh
cd /opt/studyon
# 비즈니스 지표: 로그인 성공/실패, 학습 기록 수, AI 코치 응답 시간(AI/RULE 별), 요청 제한 거절 수
docker compose -f docker-compose.prod.yml exec backend wget -qO- localhost:8080/actuator/prometheus | grep '^studyon_'
# JSON 로그에서 특정 요청 찾기 (브라우저 응답 헤더 X-Request-Id 값)
docker compose -f docker-compose.prod.yml logs backend | grep '<requestId>'
```
- `/actuator/**` 는 Caddy 가 외부에서 막습니다. Prometheus/Grafana 를 붙이려면 같은 Docker 네트워크에서 `backend:8080/actuator/prometheus` 를 수집하면 됩니다 (2GB 서버에서는 메모리 여유가 적어 기본 구성에서는 띄우지 않음).
- 요청 수 제한: 로그인·회원가입은 IP 당 1분에 10번, 나머지 API 는 300번. `.env` 의 `RATE_LIMIT_AUTH`, `RATE_LIMIT_API` 로 조정할 수 있습니다.

## 7. 문제가 생기면

| 증상 | 확인할 것 |
|---|---|
| 사이트 접속 안 됨 | 방화벽 443 열렸는지, `.env`의 DOMAIN에 `< >`나 오타가 없는지, `logs caddy` |
| 로그인이 새로고침하면 풀림 | HTTPS로 접속했는지 (refresh 쿠키는 HTTPS에서만 전송) |
| 카메라가 안 켜짐 | 주소가 `https://`인지, 브라우저 카메라 권한 |
| 화상방에서 서로 영상이 안 보임 | 방화벽 **7882/UDP**, 7881/TCP, `logs livekit` |
| 화상방 입장 시 오류 | `livekit.<DOMAIN>` 인증서 발급 여부 (`logs caddy`) |
| 배포가 429로 실패 | GitHub의 Maven/Docker 일시 제한. Actions에서 **Re-run failed jobs** |
| 429 "요청이 너무 많아요" | 요청 수 제한. 1분 뒤 다시 시도하거나 `RATE_LIMIT_*` 조정 |
| 메모리 부족으로 재시작 | `docker stats`, `free -h`로 확인. 스왑이 켜져 있는지 |

## 8. 종료 일정
무료 플랜은 가입 후 6개월이 지나거나 크레딧을 다 쓰면 끝납니다. 소리옷과 같은 날짜 기준이니, 5개월째에 계속 운영할지 정하세요. 끝낼 때는 `backup.sh`로 백업을 받고 Lightsail에서 인스턴스와 고정 IP를 삭제합니다(고정 IP는 인스턴스에서 떼어 두면 요금이 나갑니다).
