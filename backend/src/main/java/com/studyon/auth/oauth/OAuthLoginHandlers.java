package com.studyon.auth.oauth;

import com.studyon.auth.api.RefreshTokenCookie;
import com.studyon.auth.dto.AuthDtos.IssuedTokens;
import com.studyon.auth.security.ClientInfo;
import com.studyon.auth.oauth.SocialLoginService.SocialProfile;
import com.studyon.auth.service.AuthService;
import com.studyon.global.config.AppProperties;
import com.studyon.member.domain.AuthProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 소셜 로그인 성공/실패 처리
 * 성공: 회원 연결 → 일반 로그인과 같은 Refresh Token 쿠키 발급 → 프론트 /oauth/callback 으로 이동
 *       (Access Token 은 URL 에 담지 않는다. 프론트가 쿠키로 /api/auth/refresh 를 호출해 받아간다)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OAuthLoginHandlers implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    private final SocialLoginService socialLoginService;
    private final AuthService authService;
    private final RefreshTokenCookie refreshTokenCookie;
    private final AppProperties properties;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) authentication;
        SocialProfile profile = toProfile(token.getAuthorizedClientRegistrationId(), token.getPrincipal());
        Long memberId = socialLoginService.loginOrSignup(profile);
        AuthService.LoginOutcome outcome = authService.socialLogin(memberId, ClientInfo.from(request));
        log.info("social_login provider={} member={} two_factor={}", profile.provider(), memberId, outcome.challenge() != null);

        // 로그인 과정에서만 쓰던 세션은 정리 (서비스 인증은 JWT 로만 한다)
        invalidateSession(request);
        if (outcome.challenge() != null) {
            // 2단계 인증을 켠 계정: 코드 입력 화면으로. challenge 는 # 뒤에 담아 서버 로그·Referer 에 남지 않게
            response.sendRedirect(properties.oauth().successRedirect() + "#challenge="
                    + URLEncoder.encode(outcome.challenge().challenge(), StandardCharsets.UTF_8));
            return;
        }
        IssuedTokens tokens = outcome.tokens();
        response.addHeader(HttpHeaders.SET_COOKIE, refreshTokenCookie.create(tokens.refreshToken()).toString());
        response.sendRedirect(properties.oauth().successRedirect());
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        log.warn("social_login_failed reason={}", exception.getMessage());
        invalidateSession(request);
        response.sendRedirect(properties.oauth().failureRedirect());
    }

    static SocialProfile toProfile(String registrationId, OAuth2User user) {
        Map<String, Object> attrs = user.getAttributes();
        return switch (registrationId) {
            case "google" -> new SocialProfile(
                    AuthProvider.GOOGLE,
                    String.valueOf(attrs.get("sub")),
                    (String) attrs.get("email"),
                    Boolean.TRUE.equals(attrs.get("email_verified")),
                    (String) attrs.get("name"));
            case "kakao" -> new SocialProfile(
                    AuthProvider.KAKAO,
                    String.valueOf(attrs.get("id")),
                    null,
                    false,
                    kakaoNickname(attrs));
            default -> throw new IllegalArgumentException("지원하지 않는 공급자: " + registrationId);
        };
    }

    @SuppressWarnings("unchecked")
    private static String kakaoNickname(Map<String, Object> attrs) {
        if (attrs.get("kakao_account") instanceof Map<?, ?> account
                && account.get("profile") instanceof Map<?, ?> profile
                && profile.get("nickname") instanceof String nickname) {
            return nickname;
        }
        if (attrs.get("properties") instanceof Map<?, ?> props && props.get("nickname") instanceof String nickname) {
            return nickname;
        }
        return null;
    }

    private static void invalidateSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }
}
