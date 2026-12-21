package com.studyon.together;

import java.time.Duration;
import java.time.Instant;

/**
 * 공용 뽀모도로의 "지금" 계산. 서버는 시작 시각과 설정만 저장하고, 몇 라운드의 집중/휴식인지는 이 함수로 구한다.
 * 브라우저도 같은 계산(togetherTimer.ts)을 하므로 1초마다 서버에 묻지 않아도 모두의 화면이 같은 순간에 바뀐다.
 * 마지막 라운드 뒤에는 휴식이 없다: 전체 길이 = 집중 × 라운드 + 휴식 × (라운드 - 1)
 */
public final class TogetherTimer {

    private TogetherTimer() {
    }

    public enum Kind { FOCUS, BREAK, DONE }

    public record Plan(Instant startedAt, int focusMinutes, int breakMinutes, int rounds) {

        public Duration total() {
            return Duration.ofMinutes((long) focusMinutes * rounds + (long) breakMinutes * (rounds - 1));
        }

        public Instant endsAt() {
            return startedAt.plus(total());
        }
    }

    /** round 는 1부터. DONE 이면 startedAt = endsAt = 전체 종료 시각 */
    public record Phase(Kind kind, int round, Instant startedAt, Instant endsAt) {
    }

    public static Phase at(Plan plan, Instant now) {
        Instant end = plan.endsAt();
        if (!now.isBefore(end)) {
            return new Phase(Kind.DONE, plan.rounds(), end, end);
        }
        long elapsed = Math.max(0, Duration.between(plan.startedAt(), now).toMillis()); // 시계가 조금 어긋나 시작 전이면 1라운드 시작
        long focus = plan.focusMinutes() * 60_000L;
        long cycle = focus + plan.breakMinutes() * 60_000L;
        long index = elapsed / cycle;
        Instant roundStart = plan.startedAt().plusMillis(index * cycle);
        if (elapsed % cycle < focus) {
            return new Phase(Kind.FOCUS, (int) index + 1, roundStart, roundStart.plusMillis(focus));
        }
        return new Phase(Kind.BREAK, (int) index + 1, roundStart.plusMillis(focus), roundStart.plusMillis(cycle));
    }
}
