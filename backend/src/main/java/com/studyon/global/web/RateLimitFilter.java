package com.studyon.global.web;

import com.studyon.global.config.AppProperties;
import com.studyon.global.error.ErrorCode;
import com.studyon.global.security.ProblemJsonWriter;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * IP 별 요청 수 제한
 * - 로그인/회원가입/토큰 갱신: 무차별 대입(브루트포스) 공격을 막기 위해 엄격하게
 * - 그 밖의 /api: 과도한 호출(스크립트, 무한 루프 버그)로부터 작은 서버를 보호
 *
 * Spring Security 보다 먼저 실행되도록 순서를 앞에 둔다. 클라이언트 IP 는 프록시(Caddy → nginx)가 넘긴
 * X-Forwarded-For 를 Spring 의 ForwardedHeaderFilter 가 반영한 값을 사용한다.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> AUTH_PATHS = Set.of(
            "/api/auth/login", "/api/auth/2fa", "/api/auth/signup", "/api/auth/refresh",
            "/api/auth/password/forgot", "/api/auth/password/reset");

    private final AppProperties.RateLimit properties;
    private final RateLimiter limiter = new RateLimiter(System::currentTimeMillis);
    private final Counter rejected;

    public RateLimitFilter(AppProperties appProperties, MeterRegistry meterRegistry) {
        this.properties = appProperties.rateLimit();
        this.rejected = Counter.builder("studyon.ratelimit.rejected")
                .description("요청 수 제한으로 거절된 요청")
                .register(meterRegistry);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return properties == null || !properties.enabled() || !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean auth = "POST".equals(request.getMethod()) && AUTH_PATHS.contains(request.getRequestURI());
        String key = (auth ? "auth:" : "api:") + request.getRemoteAddr();
        RateLimiter.Decision decision = limiter.tryAcquire(key, auth ? properties.authPerMinute() : properties.apiPerMinute());
        if (!decision.allowed()) {
            rejected.increment();
            response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
            ProblemJsonWriter.write(response, ErrorCode.RATE_LIMITED);
            return;
        }
        chain.doFilter(request, response);
    }
}
