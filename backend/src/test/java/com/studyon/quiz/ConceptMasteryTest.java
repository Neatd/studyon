package com.studyon.quiz;

import com.studyon.quiz.mastery.ConceptMastery;
import com.studyon.quiz.mastery.ConceptMastery.Level;
import com.studyon.quiz.mastery.ConceptMastery.Mastery;
import com.studyon.quiz.mastery.ConceptMastery.Observation;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ConceptMasteryTest {

    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 12, 0);

    @Test
    void 최근에_연달아_맞히면_숙련_한_번_맞힌_건_익히는_중_틀리면_약점() {
        List<Mastery> result = ConceptMastery.compute(List.of(
                new Observation("정규화", true, NOW.minusDays(1)),
                new Observation("정규화", true, NOW.minusDays(3)),
                new Observation("정규화", true, NOW.minusDays(5)),
                new Observation("인덱스", true, NOW),
                new Observation("2단계 잠금", false, NOW.minusDays(1))), NOW);

        assertThat(result).extracting(Mastery::concept).containsExactly("2단계 잠금", "인덱스", "정규화"); // 약한 것부터
        assertThat(result).extracting(Mastery::level).containsExactly(Level.WEAK, Level.LEARNING, Level.MASTERED);
    }

    @Test
    void 오래된_결과는_덜_반영되고_표기가_달라도_같은_개념으로_묶는다() {
        List<Mastery> result = ConceptMastery.compute(List.of(
                new Observation("2단계 잠금", true, NOW.minusDays(60)), // 두 달 전에 맞힘
                new Observation("2단계잠금", false, NOW.minusDays(1)),
                new Observation("2단계 잠금", false, NOW.minusDays(2)),
                new Observation(null, true, NOW)), NOW);

        assertThat(result).hasSize(1);
        Mastery m = result.getFirst();
        assertThat(m.concept()).isEqualTo("2단계 잠금");
        assertThat(m.observations()).isEqualTo(3);
        assertThat(m.percent()).isLessThan(30); // 예전에 맞힌 건 거의 잊었다고 본다
    }
}
