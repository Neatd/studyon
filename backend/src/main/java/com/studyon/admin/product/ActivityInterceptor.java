package com.studyon.admin.product;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 로그인한 요청이면: 그날 방문(VISIT), 그리고 성공한 행동이면 그 기능을 기록한다 (ActivityTracker).
 * 실패한 요청(4xx·5xx)은 "썼다"로 세지 않는다.
 */
@Component
@RequiredArgsConstructor
public class ActivityInterceptor implements HandlerInterceptor {

    private static final String MEMBER = ActivityInterceptor.class.getName() + ".member";

    private final ActivityTracker tracker;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (request.getDispatcherType() != DispatcherType.REQUEST) {
            return true; // 비동기(SSE) 재진입은 처음 요청에서 이미 셈
        }
        Long memberId = currentMember();
        if (memberId != null) {
            request.setAttribute(MEMBER, memberId);
            tracker.record(memberId, ActivityFeature.VISIT);
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        if (!(request.getAttribute(MEMBER) instanceof Long memberId) || ex != null || response.getStatus() >= 400) {
            return;
        }
        ActivityFeature.of(request.getMethod(), request.getRequestURI())
                .ifPresent(feature -> tracker.record(memberId, feature));
    }

    private static Long currentMember() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt) {
            try {
                return Long.valueOf(jwt.getToken().getSubject());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
