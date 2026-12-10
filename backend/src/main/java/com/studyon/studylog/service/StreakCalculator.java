package com.studyon.studylog.service;

import java.time.LocalDate;
import java.util.Map;

/**
 * 연속 학습일 계산 (스프링 없이 단위 테스트할 수 있는 순수 로직)
 *
 * - "학습한 날" = 그날 집중 시간이 minSeconds 이상인 날
 * - 현재 연속일: 오늘부터 거꾸로 센다. 단, 오늘 아직 공부하지 않았으면 어제부터 센다.
 *   (아침에 앱을 열었을 때 연속 기록이 0으로 보이면 동기부여가 꺾이므로, 하루가 끝나기 전까지는 끊지 않는다)
 * - 최장 연속일: 주어진 기간 안에서 가장 길었던 연속 구간
 */
public final class StreakCalculator {

    private StreakCalculator() {
    }

    public record Streak(int current, int longest) {
    }

    public static Streak calculate(Map<LocalDate, Long> secondsByDay, LocalDate from, LocalDate today, long minSeconds) {
        int longest = 0;
        int run = 0;
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
            if (studied(secondsByDay, d, minSeconds)) {
                run++;
                longest = Math.max(longest, run);
            } else {
                run = 0;
            }
        }

        LocalDate cursor = studied(secondsByDay, today, minSeconds) ? today : today.minusDays(1);
        int current = 0;
        while (!cursor.isBefore(from) && studied(secondsByDay, cursor, minSeconds)) {
            current++;
            cursor = cursor.minusDays(1);
        }
        return new Streak(current, longest);
    }

    private static boolean studied(Map<LocalDate, Long> secondsByDay, LocalDate day, long minSeconds) {
        return secondsByDay.getOrDefault(day, 0L) >= minSeconds;
    }
}
