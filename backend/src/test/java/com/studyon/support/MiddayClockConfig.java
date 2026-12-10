package com.studyon.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Clock;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

/**
 * 테스트가 언제 돌든 서버의 "현지 시각"이 한낮(12시 전후)이 되도록 시간대를 고른 Clock.
 *
 * 학습 기록·목표·D-day 는 "오늘"을 기준으로 계산한다. 한국 시간 자정 직후에 CI 가 돌면
 * "30분 전에 시작한 세션"이 어제 기록이 되어 테스트가 시간대에 따라 깨졌다 (실제로 00:05 에 실패).
 * 실제 시각은 그대로 흐르고(Instant 는 진짜), 날짜 경계만 테스트 실행 시점에서 멀리 둔다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class MiddayClockConfig {

    public static final ZoneOffset ZONE = middayOffset();

    @Bean
    @Primary
    public Clock middayClock() {
        return Clock.system(ZONE);
    }

    private static ZoneOffset middayOffset() {
        int utcHour = ZonedDateTime.now(ZoneOffset.UTC).getHour();
        return ZoneOffset.ofHours(12 - utcHour); // -11 ~ +12 시간: 항상 유효한 오프셋
    }
}
