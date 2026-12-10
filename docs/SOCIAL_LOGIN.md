# 소셜 로그인 설정 (Google · Kakao, 둘 다 무료)

키를 넣지 않으면 소셜 로그인 버튼이 보이지 않고, 이메일 로그인만 동작합니다. 하나만 설정해도 됩니다.

아래에서 `<DOMAIN>` 은 서버 `.env` 의 DOMAIN 값입니다 (예: `16-178-197-143.sslip.io`).
로컬 개발에서는 `http://localhost:5173` 을 같이 등록하면 됩니다.

| 공급자 | Redirect URI |
|---|---|
| Google | `https://<DOMAIN>/api/login/oauth2/code/google` |
| Kakao | `https://<DOMAIN>/api/login/oauth2/code/kakao` |

## Google
1. https://console.cloud.google.com 에서 프로젝트를 만듭니다.
2. **Google 인증 플랫폼(OAuth 동의 화면)** 에서 앱 이름, 지원 이메일을 입력하고 대상(Audience)을 **외부**로 만듭니다. 테스트 상태로 두면 *테스트 사용자*로 등록한 계정만 로그인할 수 있으니, 면접 시연용이면 본인 계정을 테스트 사용자에 추가하거나 앱을 게시하세요.
3. **클라이언트 → 클라이언트 만들기 → 웹 애플리케이션**을 고르고, 승인된 리디렉션 URI 에 위 주소를 넣습니다.
4. 만들어진 **클라이언트 ID / 클라이언트 보안 비밀번호**를 `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` 에 넣습니다.

> Google 은 IP 주소를 리디렉션 주소로 허용하지 않습니다. `sslip.io` 주소는 일반 도메인처럼 동작하지만, 거절되면 도메인을 연결해야 합니다.

## Kakao
1. https://developers.kakao.com → **내 애플리케이션 → 애플리케이션 추가**
2. **앱 키**의 **REST API 키**를 `KAKAO_CLIENT_ID` 에 넣습니다.
3. **카카오 로그인**을 활성화하고 **Redirect URI** 에 위 주소를 등록합니다.
4. **동의항목**에서 *닉네임*을 필수 또는 선택 동의로 설정합니다. (이메일은 비즈니스 앱 심사가 필요해서 받지 않습니다)
5. **보안 → Client Secret** 을 생성하고 **활성화**한 뒤, 값을 `KAKAO_CLIENT_SECRET` 에 넣습니다. (이 서비스는 Secret 이 있어야 카카오 로그인을 켭니다)

메뉴 이름은 콘솔 개편에 따라 조금 다를 수 있습니다.

## 서버에 적용
```sh
cat >> /opt/studyon/.env <<'ENV'
GOOGLE_CLIENT_ID=...
GOOGLE_CLIENT_SECRET=...
KAKAO_CLIENT_ID=...
KAKAO_CLIENT_SECRET=...
ENV
cd /opt/studyon && docker compose -f docker-compose.prod.yml up -d backend
```
로그인 화면에 버튼이 생기면 완료입니다.

## 동작 방식 (설계 메모)
- 버튼 → `/api/oauth2/authorization/{google|kakao}` → 공급자 로그인 → `/api/login/oauth2/code/*` 로 돌아옴
- 백엔드가 회원을 찾거나 만들고, **일반 로그인과 같은 HttpOnly Refresh Token 쿠키**를 심은 뒤 `/oauth/callback` 으로 보냄
- 프론트는 쿠키로 `/api/auth/refresh` 를 호출해 Access Token 을 받음 → **토큰이 URL 에 노출되지 않음**
- 같은 이메일 계정 연결은 공급자가 **인증된 이메일**이라고 보장할 때만 (Google `email_verified`) → 계정 탈취 방지
