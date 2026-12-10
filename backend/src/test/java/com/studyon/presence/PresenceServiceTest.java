package com.studyon.presence;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class PresenceServiceTest {

    /** 테스트에서 시간을 앞으로 돌릴 수 있는 시계 */
    static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-12-10T12:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("Asia/Seoul");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void heartbeat_가_90초_동안_없으면_공부_중이_아니다() {
        MovableClock clock = new MovableClock();
        PresenceService presence = new PresenceService(clock, new SimpleMeterRegistry());

        presence.heartbeat(1L, true);
        presence.heartbeat(2L, true);
        presence.heartbeat(2L, true); // 같은 사람은 한 번만 센다
        assertThat(presence.studyingNow()).isEqualTo(2);

        clock.advance(Duration.ofSeconds(60));
        presence.heartbeat(1L, true);
        clock.advance(Duration.ofSeconds(40)); // 2번은 마지막 신호 후 100초
        assertThat(presence.studyingNow()).isEqualTo(1);

        presence.evictStale();
        presence.heartbeat(1L, false); // 타이머 종료
        assertThat(presence.studyingNow()).isZero();
    }
}
