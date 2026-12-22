package com.studyon.auth.security;

import com.studyon.auth.domain.RefreshToken;
import com.studyon.auth.domain.RefreshTokenRepository;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.global.security.RevokedSessions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 로그인한 기기 목록과 기기별 로그아웃.
 * 기기 = 로그인 한 번 (갱신 토큰이 바뀌어도 sessionId 로 묶임). 로그아웃시키면 그 기기의 갱신 토큰을 지우고,
 * 남은 Access Token 도 바로 막는다 (RevokedSessions).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SessionService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final RevokedSessions revokedSessions;
    private final Clock clock;

    /** current: 지금 이 요청을 보낸 기기 */
    public record SessionView(String id, String device, String ip, LocalDateTime startedAt, LocalDateTime lastUsedAt, boolean current) {
    }

    @Transactional(readOnly = true)
    public List<SessionView> list(Long memberId, String currentSessionId) {
        Set<String> seen = new HashSet<>();
        return refreshTokenRepository.findActive(memberId, LocalDateTime.now(clock)).stream()
                .filter(t -> t.getSessionId() != null && seen.add(t.getSessionId())) // 동시에 갱신돼 최신 토큰이 둘이어도 한 줄
                .map(t -> view(t, currentSessionId))
                .sorted((a, b) -> Boolean.compare(b.current(), a.current())) // 지금 기기를 맨 위로 (나머지는 최근 사용 순 유지)
                .toList();
    }

    public void revoke(Long memberId, String sessionId) {
        if (refreshTokenRepository.deleteSession(memberId, sessionId) == 0) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        revokedSessions.revoke(sessionId);
    }

    /** 지금 기기만 남기고 모두 로그아웃. 로그아웃시킨 기기 수 */
    public int revokeOthers(Long memberId, String currentSessionId) {
        int count = 0;
        Set<String> done = new HashSet<>();
        for (RefreshToken t : refreshTokenRepository.findActive(memberId, LocalDateTime.now(clock))) {
            if (t.getSessionId() != null && !t.getSessionId().equals(currentSessionId) && done.add(t.getSessionId())) {
                refreshTokenRepository.deleteSession(memberId, t.getSessionId());
                revokedSessions.revoke(t.getSessionId());
                count++;
            }
        }
        return count;
    }

    /** 토큰 재사용(탈취 의심) 등으로 한 기기를 강제로 끊을 때 */
    public void kill(Long memberId, String sessionId) {
        refreshTokenRepository.deleteSession(memberId, sessionId);
        revokedSessions.revoke(sessionId);
    }

    private static SessionView view(RefreshToken t, String current) {
        return new SessionView(t.getSessionId(), t.getDevice() == null ? DeviceLabel.UNKNOWN : t.getDevice(),
                DeviceLabel.maskIp(t.getIp()), t.getSessionStartedAt() == null ? t.getCreatedAt() : t.getSessionStartedAt(),
                t.getCreatedAt(), t.getSessionId() != null && t.getSessionId().equals(current));
    }
}
