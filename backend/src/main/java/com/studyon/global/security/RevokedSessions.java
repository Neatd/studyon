package com.studyon.global.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.studyon.global.config.AppProperties;
import org.springframework.stereotype.Component;

/**
 * 로그아웃시킨 기기(세션)의 Access Token 을 바로 막기 위한 목록.
 * Access Token 은 서명만 확인하는 JWT 라 원래는 만료(15분)까지 쓸 수 있다. 토큰에 세션 id(sid)를 담고,
 * 로그아웃시킨 sid 를 Access Token 수명 동안만 기억해 두면 그 뒤로는 저절로 만료되니 DB 조회 없이 막을 수 있다.
 * 서버 한 대의 메모리라, 여러 대로 늘리면 Redis 로 옮긴다 (ARCHITECTURE.md ADR 14).
 */
@Component
public class RevokedSessions {

    private final Cache<String, Boolean> revoked;

    public RevokedSessions(AppProperties properties) {
        this.revoked = Caffeine.newBuilder()
                .expireAfterWrite(properties.jwt().accessTokenTtl().plusMinutes(1))
                .maximumSize(100_000)
                .build();
    }

    public void revoke(String sessionId) {
        if (sessionId != null) {
            revoked.put(sessionId, Boolean.TRUE);
        }
    }

    public boolean isRevoked(String sessionId) {
        return sessionId != null && revoked.getIfPresent(sessionId) != null;
    }
}
