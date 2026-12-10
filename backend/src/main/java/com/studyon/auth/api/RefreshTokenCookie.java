package com.studyon.auth.api;

import com.studyon.global.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Refresh Token 쿠키 생성 (일반 로그인과 소셜 로그인이 같은 규칙을 쓰도록 한 곳에 둔다)
 */
@Component
@RequiredArgsConstructor
public class RefreshTokenCookie {

    public static final String NAME = "refresh_token";
    private static final String PATH = "/api/auth";

    private final AppProperties properties;

    public ResponseCookie create(String value) {
        return build(value, properties.jwt().refreshTokenTtl());
    }

    public ResponseCookie expire() {
        return build("", Duration.ZERO);
    }

    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)                              // JS 에서 읽을 수 없음 (XSS 로 탈취 불가)
                .secure(properties.jwt().secureCookie())     // 운영(HTTPS)에서는 true
                // Lax: 다른 사이트에서 오는 POST/fetch 에는 쿠키를 붙이지 않아 CSRF 를 막으면서,
                // 소셜 로그인 후 공급자 사이트에서 돌아오는 이동(top-level GET)에서는 정상 동작한다
                .sameSite("Lax")
                .path(PATH)                                  // /api/auth/** 요청에만 전송
                .maxAge(maxAge)
                .build();
    }
}
