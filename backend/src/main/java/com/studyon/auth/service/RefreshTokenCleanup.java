package com.studyon.auth.service;

import com.studyon.auth.domain.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 만료된 Refresh Token 을 매일 새벽에 정리한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenCleanup {

    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    @Transactional
    public void deleteExpiredTokens() {
        LocalDateTime now = LocalDateTime.now(clock);
        int deleted = refreshTokenRepository.deleteExpired(now);
        // 쓴 토큰은 재사용(탈취) 감지용으로 하루만 둔다
        int rotated = refreshTokenRepository.deleteRotatedBefore(now.minusDays(1));
        log.info("만료된 refresh token {}건, 하루 지난 사용한 토큰 {}건 삭제", deleted, rotated);
    }
}
