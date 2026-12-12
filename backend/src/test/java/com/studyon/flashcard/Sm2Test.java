package com.studyon.flashcard;

import com.studyon.flashcard.domain.ReviewGrade;
import com.studyon.flashcard.domain.Sm2;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class Sm2Test {

    private final LocalDateTime now = LocalDateTime.of(2026, 12, 13, 9, 0);

    @Test
    void 알면_1일_6일_그다음은_ease_배로_간격이_늘어난다() {
        Sm2.State s = new Sm2.State(0, Sm2.INITIAL_EASE, 0, 0, now);
        s = Sm2.next(s, ReviewGrade.GOOD, now);
        assertThat(s.intervalDays()).isEqualTo(1);
        assertThat(s.dueAt()).isEqualTo(LocalDateTime.of(2026, 12, 14, 4, 0)); // 다음 날 새벽부터 복습 대상
        s = Sm2.next(s, ReviewGrade.GOOD, now);
        assertThat(s.intervalDays()).isEqualTo(6);
        s = Sm2.next(s, ReviewGrade.GOOD, now);
        assertThat(s.intervalDays()).isEqualTo(15);
    }

    @Test
    void 모르면_10분_뒤_다시_보고_연속_기록과_ease_가_줄어든다() {
        Sm2.State s = new Sm2.State(15, 2.5, 3, 0, now);
        Sm2.State again = Sm2.next(s, ReviewGrade.AGAIN, now);
        assertThat(again.reps()).isZero();
        assertThat(again.lapses()).isEqualTo(1);
        assertThat(again.ease()).isEqualTo(2.3);
        assertThat(again.dueAt()).isEqualTo(now.plusMinutes(10));
    }

    @Test
    void ease_는_1_3_아래로_내려가지_않는다() {
        Sm2.State s = new Sm2.State(1, 1.35, 1, 5, now);
        for (int i = 0; i < 5; i++) {
            s = Sm2.next(s, ReviewGrade.AGAIN, now);
        }
        assertThat(s.ease()).isEqualTo(Sm2.MIN_EASE);
    }
}
