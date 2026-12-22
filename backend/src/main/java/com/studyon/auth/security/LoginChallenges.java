package com.studyon.auth.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.studyon.auth.service.SecureTokens;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * 비밀번호(또는 소셜 로그인)는 통과했고 2단계 인증 코드만 남은 로그인. 5분 동안, 코드는 5번까지 틀릴 수 있다.
 * 브라우저에는 무작위 문자열만 주고 서버 메모리에 (해시 → 회원, 남은 시도) 로 둔다. 서버를 여러 대로 늘리면 Redis 로.
 */
@Component
public class LoginChallenges {

    static final Duration TTL = Duration.ofMinutes(5);
    static final int MAX_ATTEMPTS = 5;

    private record Pending(Long memberId, int attemptsLeft) {
    }

    private final Cache<String, Pending> pending = Caffeine.newBuilder().expireAfterWrite(TTL).maximumSize(50_000).build();

    public String issue(Long memberId) {
        String token = SecureTokens.newToken();
        pending.put(SecureTokens.sha256(token), new Pending(memberId, MAX_ATTEMPTS));
        return token;
    }

    /** 아직 유효하면 회원 id (시도 횟수는 그대로) */
    public Optional<Long> peek(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(pending.getIfPresent(SecureTokens.sha256(token))).map(Pending::memberId);
    }

    /** 틀린 코드: 시도를 하나 줄이고, 다 쓰면 이 로그인은 처음부터 다시 */
    public void fail(String token) {
        String key = SecureTokens.sha256(token);
        pending.asMap().computeIfPresent(key, (k, p) -> p.attemptsLeft() <= 1 ? null : new Pending(p.memberId(), p.attemptsLeft() - 1));
    }

    public void complete(String token) {
        pending.invalidate(SecureTokens.sha256(token));
    }

    public long ttlSeconds() {
        return TTL.toSeconds();
    }
}
