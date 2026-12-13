package com.studyon.quiz;

import com.studyon.quiz.share.StudyQuizRanking.Attempt;
import com.studyon.quiz.share.StudyQuizRanking.Entry;
import com.studyon.quiz.share.StudyQuizRanking;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StudyQuizRankingTest {

    static final LocalDateTime T = LocalDateTime.of(2026, 12, 13, 10, 0);

    @Test
    void 순위는_첫_도전_점수로_매기고_다시_풀어_오른_점수는_최고_점수로만_보여준다() {
        List<Entry> ranking = StudyQuizRanking.rank(List.of(
                new Attempt(1L, 10L, 6, 10, T),
                new Attempt(2L, 20L, 8, 10, T.plusMinutes(1)),
                new Attempt(3L, 10L, 10, 10, T.plusMinutes(2)))); // 10번 회원이 다시 풀어 만점

        assertThat(ranking).extracting(Entry::memberId).containsExactly(20L, 10L);
        Entry retried = ranking.get(1);
        assertThat(retried.rank()).isEqualTo(2);
        assertThat(retried.firstPercent()).isEqualTo(60);
        assertThat(retried.bestPercent()).isEqualTo(100);
        assertThat(retried.attempts()).isEqualTo(2);
    }

    @Test
    void 같은_점수는_같은_등수이고_먼저_푼_사람이_위에_온다() {
        List<Entry> ranking = StudyQuizRanking.rank(List.of(
                new Attempt(1L, 30L, 5, 5, T.plusMinutes(5)),
                new Attempt(2L, 10L, 5, 5, T),
                new Attempt(3L, 20L, 3, 5, T.plusMinutes(1))));

        assertThat(ranking).extracting(Entry::memberId).containsExactly(10L, 30L, 20L);
        assertThat(ranking).extracting(Entry::rank).containsExactly(1, 1, 3);
    }

    @Test
    void 문제별_정답률은_멤버마다_첫_풀이만_센다() {
        assertThat(StudyQuizRanking.firstAttemptIds(List.of(
                new Attempt(1L, 10L, 1, 3, T),
                new Attempt(2L, 20L, 1, 3, T),
                new Attempt(3L, 10L, 3, 3, T)))).containsExactly(1L, 2L);
        assertThat(StudyQuizRanking.rank(List.of())).isEmpty();
    }
}
