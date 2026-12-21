package com.studyon.together;

import com.studyon.together.TogetherTimer.Kind;
import com.studyon.together.TogetherTimer.Phase;
import com.studyon.together.TogetherTimer.Plan;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TogetherTimerTest {

    private static final Instant T0 = Instant.parse("2026-12-21T12:00:00Z");
    private static final Plan PLAN = new Plan(T0, 25, 5, 3); // 25 + 5 + 25 + 5 + 25 = 85분

    private static Phase at(int minutes, int seconds) {
        return TogetherTimer.at(PLAN, T0.plus(Duration.ofMinutes(minutes).plusSeconds(seconds)));
    }

    @Test
    void 마지막_라운드_뒤에는_휴식이_없다() {
        assertThat(PLAN.total()).isEqualTo(Duration.ofMinutes(85));
        assertThat(new Plan(T0, 50, 10, 1).total()).isEqualTo(Duration.ofMinutes(50));
    }

    @Test
    void 지금이_몇_라운드의_집중인지_휴식인지_계산한다() {
        assertThat(at(0, 0)).isEqualTo(new Phase(Kind.FOCUS, 1, T0, T0.plusSeconds(25 * 60)));
        assertThat(at(24, 59).kind()).isEqualTo(Kind.FOCUS);
        assertThat(at(25, 0)).isEqualTo(new Phase(Kind.BREAK, 1, T0.plusSeconds(25 * 60), T0.plusSeconds(30 * 60)));
        assertThat(at(30, 0)).isEqualTo(new Phase(Kind.FOCUS, 2, T0.plusSeconds(30 * 60), T0.plusSeconds(55 * 60)));
        assertThat(at(57, 0).kind()).isEqualTo(Kind.BREAK);
        assertThat(at(57, 0).round()).isEqualTo(2);
        assertThat(at(84, 59)).isEqualTo(new Phase(Kind.FOCUS, 3, T0.plusSeconds(60 * 60), T0.plusSeconds(85 * 60)));
    }

    @Test
    void 끝났거나_시계가_조금_앞서면() {
        assertThat(at(85, 0)).isEqualTo(new Phase(Kind.DONE, 3, T0.plusSeconds(85 * 60), T0.plusSeconds(85 * 60)));
        assertThat(TogetherTimer.at(PLAN, T0.minusSeconds(3)).kind()).isEqualTo(Kind.FOCUS);
        assertThat(TogetherTimer.at(PLAN, T0.minusSeconds(3)).round()).isEqualTo(1);
    }
}
