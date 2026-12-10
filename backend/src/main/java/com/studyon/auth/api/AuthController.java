package com.studyon.auth.api;

import com.studyon.auth.dto.AuthDtos.IssuedTokens;
import com.studyon.auth.dto.AuthDtos.LoginRequest;
import com.studyon.auth.dto.AuthDtos.SignupRequest;
import com.studyon.auth.dto.AuthDtos.TokenResponse;
import com.studyon.auth.service.AuthService;
import com.studyon.auth.oauth.SocialLoginProviders;
import com.studyon.member.dto.MemberDtos.MemberResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

    @Operation(summary = "로그인", description = "Access Token 은 응답 바디로, Refresh Token 은 HttpOnly 쿠키로 내려준다.")
    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return withRefreshCookie(authService.login(request));
    }

    @Operation(summary = "Access Token 재발급", description = "refresh_token 쿠키로 새 토큰 쌍을 발급한다 (Rotation).")
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        return withRefreshCookie(authService.refresh(refreshToken));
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
