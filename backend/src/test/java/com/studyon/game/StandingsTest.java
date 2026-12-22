package com.studyon.game;

import com.studyon.game.Standings.Standing;
import com.studyon.game.Xp.Activity;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StandingsTest {

    private static final Standings STANDINGS = Standings.of(Map.of(
            1L, new Activity(60 * 60, 0, 0, 0),
            2L, new Activity(30 * 60, 0, 0, 0),
            3L, new Activity(0, 0, 0, 60),
            4L, Activity.NONE));

    @Test
    void 한_번_정렬해_두고_같은_XP는_같은_등수_표시는_회원_번호순() {
        assertThat(STANDINGS.all()).extracting(Standing::memberId).containsExactly(1L, 3L, 2L, 4L);
        assertThat(STANDINGS.all()).extracting(Standing::rank).containsExactly(1, 1, 3, 4);
        assertThat(STANDINGS.size()).isEqualTo(4);
    }

    @Test
    void 상위_N명과_내_등수는_꺼내기만_한다() {
        assertThat(STANDINGS.top(2)).extracting(Standing::memberId).containsExactly(1L, 3L);
        assertThat(STANDINGS.top(10)).hasSize(4);
        assertThat(STANDINGS.find(2L)).get().extracting(Standing::rank).isEqualTo(3);
        assertThat(STANDINGS.find(99L)).isEmpty();
        assertThat(STANDINGS.activityOf(99L)).isEqualTo(Activity.NONE);
        assertThat(STANDINGS.activityOf(1L).focusSeconds()).isEqualTo(3600);
    }
}
