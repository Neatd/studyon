package com.studyon.auth.api;

import com.studyon.auth.dto.AuthDtos.IssuedTokens;
import com.studyon.auth.dto.AuthDtos.LoginRequest;
import com.studyon.auth.dto.AuthDtos.SignupRequest;
import com.studyon.auth.dto.AuthDtos.TokenResponse;
import com.studyon.auth.dto.AuthDtos.TwoFactorLoginRequest;
import com.studyon.auth.security.ClientInfo;
import com.studyon.auth.service.AuthService;
import com.studyon.auth.oauth.SocialLoginProviders;
import com.studyon.member.dto.MemberDtos.MemberResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Auth", description = "회원가입 / 로그인 / 토큰 갱신")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final String REFRESH_COOKIE = RefreshTokenCookie.NAME;

    private final AuthService authService;
    private final RefreshTokenCookie refreshTokenCookie;
    private final SocialLoginProviders socialLoginProviders;

    @Operation(summary = "사용 가능한 소셜 로그인 목록", description = "서버에 키가 설정된 공급자만 반환 (예: [\"google\", \"kakao\"])")
    @GetMapping("/providers")
    public List<String> providers() {
        return socialLoginProviders.enabled();
    }

    @Operation(summary = "회원가입")
    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public MemberResponse signup(@Valid @RequestBody SignupRequest request) {
        return authService.signup(request);
    }

    @Operation(summary = "로그인", description = """
            Access Token 은 응답 바디로, Refresh Token 은 HttpOnly 쿠키로 내려준다.
            2단계 인증을 켠 계정은 토큰 대신 `{twoFactorRequired: true, challenge, expiresIn}` 을 받고, /api/auth/2fa 로 코드를 보낸다.""")
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        AuthService.LoginOutcome outcome = authService.login(request, ClientInfo.from(http));
        if (outcome.challenge() != null) {
            return ResponseEntity.ok(outcome.challenge());
        }
        return withRefreshCookie(outcome.tokens());
    }

    @Operation(summary = "로그인 2단계: 인증 앱 코드", description = "로그인에서 받은 challenge 와 인증 앱의 6자리 코드(또는 복구 코드). 5분 안, 5번까지")
    @PostMapping("/2fa")
    public ResponseEntity<TokenResponse> twoFactor(@Valid @RequestBody TwoFactorLoginRequest request, HttpServletRequest http) {
        return withRefreshCookie(authService.completeTwoFactor(request.challenge(), request.code(), ClientInfo.from(http)));
    }

    @Operation(summary = "Access Token 재발급", description = "refresh_token 쿠키로 새 토큰 쌍을 발급한다 (Rotation). 이미 쓴 토큰이 1분 뒤에 다시 오면 탈취로 보고 그 기기를 로그아웃시킨다.")
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
                                                 HttpServletRequest http) {
        return withRefreshCookie(authService.refresh(refreshToken, ClientInfo.from(http)));
    }

    @Operation(summary = "로그아웃")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        authService.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.expire().toString())
                .build();
    }

    private ResponseEntity<TokenResponse> withRefreshCookie(IssuedTokens tokens) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.create(tokens.refreshToken()).toString())
                .body(tokens.body());
    }
}
