package com.studyon.game;

import com.studyon.game.Badges.Badge;
import com.studyon.game.Badges.Stats;
import com.studyon.game.GameService.LeagueEntry;
import com.studyon.game.Xp.Activity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class XpTest {

    @Test
    void XP는_집중_분_문제집_정답_복습을_더한다() {
        assertThat(Xp.of(new Activity(90 * 60 + 59, 2, 7, 3))).isEqualTo(90 + 10 + 7 + 3);
        assertThat(Xp.of(Activity.NONE)).isZero();
    }

    @Test
    void 레벨은_갈수록_더_많은_XP가_필요하다() {
        assertThat(Xp.level(0).level()).isEqualTo(1);
        assertThat(Xp.level(99).level()).isEqualTo(1);
        assertThat(Xp.level(100).level()).isEqualTo(2);
        assertThat(Xp.level(299).level()).isEqualTo(2);
        assertThat(Xp.level(300).level()).isEqualTo(3);
        assertThat(Xp.level(200).progressPercent()).isEqualTo(50);
        assertThat(Xp.level(Xp.xpForLevel(10)).title()).isEqualTo("집중러");
        assertThat(Xp.level(0).title()).isEqualTo("새싹");
    }

    @Test
    void 배지는_조건을_채우면_받고_진행도는_목표에서_멈춘다() {
        List<Badge> badges = Badges.evaluate(new Stats(700, 8, 3, false, 120, true, false, 1, 0));
        assertThat(badges).hasSize(12);
        assertThat(earned(badges)).containsExactlyInAnyOrder("FIRST_FOCUS", "FOCUS_10H", "STREAK_7", "CARDS_100", "NIGHT_OWL", "TOGETHER");
        Badge quiz10 = badges.stream().filter(b -> b.code().equals("QUIZ_10")).findFirst().orElseThrow();
        assertThat(quiz10.progress()).isEqualTo(3);
        Badge cards = badges.stream().filter(b -> b.code().equals("CARDS_100")).findFirst().orElseThrow();
        assertThat(cards.progress()).isEqualTo(cards.target());
    }

    @Test
    void 리그는_같은_XP를_같은_등수로_매긴다() {
        List<LeagueEntry> ranked = GameService.rank(Map.of(
                1L, new Activity(60 * 60, 0, 0, 0),
                2L, new Activity(30 * 60, 0, 0, 0),
                3L, new Activity(0, 0, 0, 60),
                4L, Activity.NONE), 3L);
        assertThat(ranked).extracting(LeagueEntry::memberId).containsExactly(1L, 3L, 2L, 4L);
        assertThat(ranked).extracting(LeagueEntry::rank).containsExactly(1, 1, 3, 4);
        assertThat(ranked.get(1).me()).isTrue();
    }

    private static List<String> earned(List<Badge> badges) {
        return badges.stream().filter(Badge::earned).map(Badge::code).toList();
    }
}
