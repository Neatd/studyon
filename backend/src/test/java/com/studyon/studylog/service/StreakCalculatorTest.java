package com.studyon.studylog.service;

import com.studyon.studylog.service.StreakCalculator.Streak;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StreakCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);
    private static final LocalDate FROM = TODAY.minusDays(30);

    private static Map<LocalDate, Long> days(int... daysAgo) {
        Map<LocalDate, Long> map = new HashMap<>();
        for (int d : daysAgo) {
            map.put(TODAY.minusDays(d), 1800L);
        }
        return map;
    }

    @Test
    @DisplayName("오늘까지 3일 연속 공부했으면 현재 연속일은 3")
    void currentStreakIncludingToday() {
        Streak streak = StreakCalculator.calculate(days(0, 1, 2, 5), FROM, TODAY, 60);
        assertThat(streak.current()).isEqualTo(3);
        assertThat(streak.longest()).isEqualTo(3);
    }

    @Test
    @DisplayName("오늘 아직 공부하지 않았으면 어제까지의 연속 기록을 유지한다")
    void todayNotYetStudied() {
        Streak streak = StreakCalculator.calculate(days(1, 2, 3, 4), FROM, TODAY, 60);
        assertThat(streak.current()).isEqualTo(4);
    }

    @Test
    @DisplayName("어제를 건너뛰었으면 연속 기록이 끊긴다")
    void brokenStreak() {
        Streak streak = StreakCalculator.calculate(days(2, 3, 4, 5, 6), FROM, TODAY, 60);
        assertThat(streak.current()).isZero();
        assertThat(streak.longest()).isEqualTo(5);
    }

    @Test
    @DisplayName("기준 시간보다 짧게 공부한 날은 학습일로 치지 않는다")
    void minimumSeconds() {
        Map<LocalDate, Long> map = days(1, 2);
        map.put(TODAY, 30L);
        Streak streak = StreakCalculator.calculate(map, FROM, TODAY, 60);
        assertThat(streak.current()).isEqualTo(2); // 오늘 30초는 미달 → 어제부터 센다
    }
}
