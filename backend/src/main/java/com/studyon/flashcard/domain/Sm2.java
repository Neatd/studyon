package com.studyon.flashcard.domain;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * SM-2 간격 반복 (SuperMemo 2, Anki 의 바탕이 된 알고리즘)을 순수 함수로.
 * - 모르면(AGAIN): 10분 뒤 다시, 연속 정답 수 초기화, 쉬움 정도(ease) 0.2 감소
 * - 알면: 1일 → 6일 → 이전 간격 × ease 로 늘린다. 어려움은 ×1.2 로 조금만, 쉬움은 ×1.3 더
 * - ease 는 1.3 아래로 내려가지 않는다 (간격이 영원히 짧아지는 것 방지)
 */
public final class Sm2 {

    public static final double INITIAL_EASE = 2.5;
    public static final double MIN_EASE = 1.3;
    public static final Duration RELEARN = Duration.ofMinutes(10);

    private Sm2() {
    }

    public record State(int intervalDays, double ease, int reps, int lapses, LocalDateTime dueAt) {
    }

    public static State next(State current, ReviewGrade grade, LocalDateTime now) {
        int q = grade.quality();
        double ease = Math.max(MIN_EASE, current.ease() + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)));
        if (grade == ReviewGrade.AGAIN) {
            return new State(0, Math.max(MIN_EASE, current.ease() - 0.2), 0, current.lapses() + 1, now.plus(RELEARN));
        }
        int reps = current.reps() + 1;
        int interval;
        if (reps == 1) {
            interval = grade == ReviewGrade.EASY ? 3 : 1;
        } else if (reps == 2) {
            interval = grade == ReviewGrade.HARD ? 3 : 6;
        } else {
            double factor = switch (grade) {
                case HARD -> 1.2;
                case EASY -> current.ease() * 1.3;
                default -> current.ease();
            };
            interval = (int) Math.max(current.intervalDays() + 1, Math.round(Math.max(1, current.intervalDays()) * factor));
        }
        interval = Math.min(interval, 365);
        return new State(interval, ease, reps, current.lapses(), now.toLocalDate().plusDays(interval).atTime(4, 0));
    }
}
