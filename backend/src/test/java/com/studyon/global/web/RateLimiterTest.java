package com.studyon.global.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

    private final AtomicLong now = new AtomicLong(1_000_000L * 60_000); // 분 단위 경계에서 시작
    private final RateLimiter limiter = new RateLimiter(now::get);

    @Test
    @DisplayName("1분에 허용 횟수까지만 통과하고, 초과하면 다음 분까지 남은 초를 알려준다")
    void limitPerMinute() {
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("ip-1", 3).allowed()).isTrue();
        }
        now.addAndGet(20_000); // 20초 경과
        RateLimiter.Decision rejected = limiter.tryAcquire("ip-1", 3);
        assertThat(rejected.allowed()).isFalse();
        assertThat(rejected.retryAfterSeconds()).isEqualTo(40);
    }

    @Test
    @DisplayName("다음 1분이 되면 다시 허용되고, IP 마다 따로 센다")
    void resetsAndSeparatesKeys() {
        limiter.tryAcquire("ip-1", 1);
        assertThat(limiter.tryAcquire("ip-1", 1).allowed()).isFalse();
        assertThat(limiter.tryAcquire("ip-2", 1).allowed()).isTrue();

        now.addAndGet(60_000);
        assertThat(limiter.tryAcquire("ip-1", 1).allowed()).isTrue();
    }
}
