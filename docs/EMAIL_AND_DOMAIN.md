# 메일 발송과 내 도메인 연결

StudyOn 은 **도메인과 메일이 없어도 그대로 동작**하도록 만들어져 있습니다.

| 항목 | 지금 (0원) | 나중에 (선택) |
|---|---|---|
| 주소 | `https://16-178-197-143.sslip.io` (고정 IP 기반 무료 주소) | `https://studyon.kr` 같은 내 도메인 |
| 비밀번호 재설정 메일 | 서버 로그에 링크가 남음, 또는 Gmail 앱 비밀번호로 실제 발송 | 내 도메인 주소(`no-reply@studyon.kr`)로 발송 |

주소와 관련된 설정은 전부 `.env` 의 `DOMAIN` 한 줄에서 나옵니다.

- HTTPS 인증서
- CORS
- 화상 서버 주소 `livekit.<DOMAIN>`
- 메일 속 링크 `APP_BASE_URL`

그래서 도메인을 바꿀 때 코드는 고치지 않아도 됩니다.

---

## 1. 메일 발송 켜기 (0원: Gmail 앱 비밀번호)

메일을 설정하지 않으면 비밀번호 재설정을 요청했을 때 링크가 **서버 로그에만** 남습니다. 운영자는 아래 명령으로 그 링크를 확인할 수 있습니다.

```bash
cd /opt/studyon && docker compose logs backend | grep "메일 미발송"
```

실제로 메일을 보내려면 Gmail 계정 하나를 SMTP 서버로 쓰면 됩니다. 하루 약 500통까지 무료입니다.

1. Google 계정 → 보안 → **2단계 인증**을 켭니다. 앱 비밀번호를 만들려면 2단계 인증이 필요합니다.
2. https://myaccount.google.com/apppasswords 에서 앱 이름(예: `studyon`)을 넣고 만듭니다. **16자리 앱 비밀번호**가 나옵니다. 이 값은 계정 비밀번호가 아닙니다.
3. 서버의 `/opt/studyon/.env` 에 추가합니다.
   ```bash
   MAIL_HOST=smtp.gmail.com
   MAIL_PORT=587
   MAIL_USERNAME=내계정@gmail.com
   MAIL_PASSWORD=앱비밀번호16자리(공백없이)
   MAIL_FROM=StudyOn <내계정@gmail.com>
   ```
4. 백엔드를 다시 띄웁니다.
   ```bash
   cd /opt/studyon && docker compose -f docker-compose.prod.yml up -d backend
   ```
5. 사이트에서 **로그인 → 비밀번호를 잊으셨나요?** 를 눌러 내 이메일로 받아봅니다.

> 왜 587 포트인가요? Lightsail 과 EC2 는 스팸 방지를 위해 25번 포트를 막지만, 587(STARTTLS)은 열려 있습니다.

### 확인과 문제 해결

| 증상 | 확인할 것 |
|---|---|
| 메일이 안 옴 | 스팸함을 봅니다. `docker compose logs backend \| grep 메일` 에서 `메일 발송 실패` 로그를 확인합니다. |
| `535 Authentication failed` | 앱 비밀번호를 공백 없이 넣었는지, 2단계 인증이 켜져 있는지 확인합니다. |
| 보낸 사람이 이상함 | Gmail 은 `MAIL_FROM` 주소를 로그인한 계정 주소로 바꿉니다. 두 값을 같게 맞춥니다. |
| 발송량 모니터링 | Prometheus 지표 `studyon_mail_total{result="sent\|failure\|logged"}` 를 봅니다. |

메일 서버가 장애여도 서비스는 멈추지 않습니다. 발송 실패는 로그만 남기고, 헬스체크에서도 메일 상태는 제외되어 있습니다.

---

## 2. 내 도메인 연결하기 (나중에)

### 2-1. 도메인 사기

비용은 1년에 약 1~2만 원입니다(`.com` 기준, `.kr`·`.xyz` 등은 가격이 다릅니다). 다음 중 아무 곳이나 됩니다.

- **Cloudflare Registrar**: 원가 판매이고 DNS 도 무료입니다.
- **가비아, 후이즈**: 국내 업체이며 `.kr` 도메인을 살 수 있습니다.
- **Route 53**: AWS 콘솔에서 바로 살 수 있지만, 호스팅 영역 비용이 월 0.5달러 따로 듭니다.

### 2-2. DNS 레코드 두 개 만들기

도메인을 산 곳의 DNS 관리 화면에서 **A 레코드** 두 개를 만듭니다.

| 이름(호스트) | 타입 | 값 | 용도 |
|---|---|---|---|
| `@` (루트) | A | `16.178.197.143` (Lightsail 고정 IP) | 웹사이트 |
| `livekit` | A | `16.178.197.143` | 화상 스터디 서버 |

> Cloudflare 를 쓴다면 두 레코드 모두 **프록시(주황 구름)를 끄고 DNS only** 로 둡니다. Caddy 가 직접 인증서를 받아야 하고, 화상 WebRTC 트래픽은 Cloudflare 프록시를 통과하지 못합니다.

반영되었는지는 이렇게 확인합니다. 몇 분에서 몇 시간 걸릴 수 있습니다.

```bash
dig +short studyon.kr          # → 16.178.197.143
dig +short livekit.studyon.kr  # → 16.178.197.143
```

### 2-3. 서버 `.env` 한 줄 바꾸기

```bash
sudo nano /opt/studyon/.env
# DOMAIN=16-178-197-143.sslip.io  →  DOMAIN=studyon.kr

cd /opt/studyon && docker compose -f docker-compose.prod.yml up -d
docker compose -f docker-compose.prod.yml logs -f caddy   # "certificate obtained successfully" 가 보이면 완료
```

Caddy 가 새 도메인의 HTTPS 인증서를 자동으로 받습니다. 백엔드의 CORS, 화상 서버 주소, 메일 링크도 새 도메인으로 바뀝니다.

### 2-4. 도메인을 바꾼 뒤 함께 바꿀 것

- [ ] **소셜 로그인 Redirect URI** (`docs/SOCIAL_LOGIN.md`)
  - Google Cloud Console에 `https://studyon.kr/api/login/oauth2/code/google` 을 추가합니다.
  - Kakao Developers에 `https://studyon.kr/api/login/oauth2/code/kakao` 를 추가하고, 플랫폼 → Web 사이트 도메인에도 추가합니다.
- [ ] **GitHub Secrets `SERVER_HOST`**: IP 를 그대로 써도 됩니다. 배포는 SSH 로 IP 에 접속합니다.
- [ ] **README 의 데모 주소**
- [ ] (선택) 옛 sslip.io 주소를 새 도메인으로 보내려면 `deploy/Caddyfile` 끝에 아래를 추가합니다.
  ```
  16-178-197-143.sslip.io {
  	redir https://studyon.kr{uri} permanent
  }
  ```

> 로그인 상태(refresh 쿠키)는 도메인별로 저장되므로, 도메인을 바꾼 직후에는 사용자들이 한 번씩 다시 로그인해야 합니다.

---

## 3. 내 도메인으로 메일 보내기 (도메인을 산 뒤, 선택)

Gmail 로 보내도 기능에는 문제가 없습니다. 다만 `no-reply@studyon.kr` 처럼 내 도메인 주소로 보내면 더 신뢰감을 주고 스팸함에 덜 들어갑니다. 아래 서비스는 모두 SMTP 를 지원하므로 **코드는 그대로 두고 `.env` 의 MAIL_* 만 바꾸면** 됩니다.

| 서비스 | 무료 한도 (변경될 수 있음) | SMTP 설정 |
|---|---|---|
| **Resend** | 월 3,000통 / 하루 100통 | `smtp.resend.com:587`, 사용자 `resend`, 비밀번호 = API 키 |
| **Brevo** | 하루 300통 | `smtp-relay.brevo.com:587` |
| **Amazon SES** | 사용량에 따라 1,000통당 약 0.1달러 | `email-smtp.<리전>.amazonaws.com:587`, SMTP 자격 증명 따로 발급 |

어떤 서비스를 쓰든 순서는 같습니다.

1. 서비스에서 **도메인 추가** 를 선택합니다. 도메인 소유 확인과 발송 인증용 DNS 레코드가 나옵니다.
2. 그 레코드를 도메인 DNS 에 그대로 추가합니다.
   - **SPF** (TXT): 이 서비스가 내 도메인 이름으로 메일을 보내도 된다는 허가입니다.
   - **DKIM** (TXT 또는 CNAME): 메일에 디지털 서명을 붙여 위조가 아님을 증명합니다.
   - **DMARC** (TXT, `_dmarc`): SPF/DKIM 이 실패한 메일을 어떻게 처리할지 정하는 정책입니다. 처음에는 `v=DMARC1; p=none;` 으로 시작합니다.
3. 서비스 화면에서 **Verified** 가 뜨면 `.env` 를 바꿉니다.
   ```bash
   MAIL_HOST=smtp.resend.com
   MAIL_PORT=587
   MAIL_USERNAME=resend
   MAIL_PASSWORD=re_xxxxxxxx
   MAIL_FROM=StudyOn <no-reply@studyon.kr>
   ```
4. `docker compose -f docker-compose.prod.yml up -d backend` 로 다시 띄웁니다.

> Amazon SES 는 처음에 **샌드박스** 상태입니다. 이때는 인증한 주소로만 보낼 수 있으므로, 콘솔에서 프로덕션 액세스를 요청해야 실제 사용자에게 보낼 수 있습니다.

---

## 비용 요약

| 단계 | 월 비용 |
|---|---|
| 지금 (sslip.io + Gmail) | 0원 (Lightsail 비용만) |
| 도메인 추가 | 연 1~2만 원 (월 약 1,000~1,700원) |
| 내 도메인 메일 (Resend/Brevo 무료 한도 내) | 0원 |
