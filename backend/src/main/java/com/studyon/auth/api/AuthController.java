package com.studyon.auth.api;

import com.studyon.auth.dto.AuthDtos.IssuedTokens;
import com.studyon.auth.dto.AuthDtos.LoginRequest;
import com.studyon.auth.dto.AuthDtos.SignupRequest;
import com.studyon.auth.dto.AuthDtos.TokenResponse;
import com.studyon.auth.service.AuthService;
import com.studyon.global.config.AppProperties;
import com.studyon.member.dto.MemberDtos.MemberResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@Tag(name = "Auth", description = "회원가입 / 로그인 / 토큰 갱신")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    static final String REFRESH_COOKIE = "refresh_token";
    private static final String COOKIE_PATH = "/api/auth";

    private final AuthService authService;
    private final AppProperties properties;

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
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .build();
    }

    private ResponseEntity<TokenResponse> withRefreshCookie(IssuedTokens tokens) {
        ResponseCookie cookie = refreshCookie(tokens.refreshToken(), properties.jwt().refreshTokenTtl());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(tokens.body());
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)                              // JS 에서 읽을 수 없음 (XSS 로 탈취 불가)
                .secure(properties.jwt().secureCookie())     // 운영(HTTPS)에서는 true
                .sameSite("Strict")                          // 다른 사이트에서 오는 요청에는 쿠키를 붙이지 않음 (CSRF 방지)
                .path(COOKIE_PATH)                           // /api/auth/** 요청에만 전송
                .maxAge(maxAge)
                .build();
    }
}
