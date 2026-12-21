package com.studyon.analytics;

import com.studyon.analytics.LearningAnalytics.Attempt;
import com.studyon.analytics.LearningAnalytics.Insight;
import com.studyon.analytics.LearningAnalytics.Report;
import com.studyon.analytics.LearningAnalytics.Review;
import com.studyon.analytics.LearningAnalytics.Session;
import com.studyon.analytics.LearningAnalytics.SubjectInfo;
import com.studyon.studylog.domain.PostureIssue;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LearningAnalyticsTest {

    static final LocalDate MONDAY = LocalDate.of(2026, 12, 21);
    static final Map<Long, SubjectInfo> SUBJECTS = Map.of(1L, new SubjectInfo(1L, "수학", "#4f46e5"), 2L, new SubjectInfo(2L, "영어", "#059669"));

    static Session session(LocalDateTime start, int minutes, int focusMinutes, Integer posture, Long subjectId) {
        return new Session(start, start.plusMinutes(minutes), focusMinutes * 60, posture, 0, subjectId, Map.of());
    }

    @Test
    void 자정을_넘는_세션은_걸친_시간마다_겹친_만큼_나눠_담는다() {
        // 23:30~01:10 (100분 중 90분 집중 = 90%)
        Report r = LearningAnalytics.analyze(List.of(session(MONDAY.minusDays(1).atTime(23, 30), 100, 90, 80, null)),
                List.of(), List.of(), Map.of(), MONDAY, 60);
        assertThat(r.hours().get(23).focusMinutes()).isEqualTo(27);
        assertThat(r.hours().get(0).focusMinutes()).isEqualTo(54);
        assertThat(r.hours().get(1).focusMinutes()).isEqualTo(9);
        assertThat(r.hours().get(0).focusRate()).isEqualTo(90); // 0시는 꽉 찬 1시간이라 표본 충분
        assertThat(r.hours().get(23).focusRate()).isNull();     // 30분은 표본 부족
        assertThat(r.heatmap().minutes()[6][23]).isEqualTo(27);  // 일요일 23시
        assertThat(r.heatmap().minutes()[0][0]).isEqualTo(54);   // 월요일 0시
    }

    @Test
    void 패턴에서_인사이트를_만든다() {
        List<Session> sessions = new ArrayList<>();
        for (int d = 0; d < 56; d++) {
            LocalDate day = MONDAY.minusDays(d);
            if (day.getDayOfWeek().getValue() >= 6 && d % 3 != 0) {
                continue;
            }
            // 밤 21시 긴 세션: 자세 70, 집중 80% / 아침 9시 짧은 세션: 자세 85, 집중 95%
            sessions.add(new Session(day.atTime(21, 0), day.atTime(22, 30), 72 * 60, 70, 3, d < 28 ? 1L : 2L,
                    Map.of(PostureIssue.FORWARD_HEAD, 3)));
            if (d % 2 == 0) {
                sessions.add(session(day.atTime(9, 0), 40, 38, 85, 1L));
            }
        }
        Report r = LearningAnalytics.analyze(sessions, List.of(new Attempt(MONDAY.minusDays(2).atTime(10, 0), 9, 10)),
                List.of(new Review(MONDAY.minusDays(9).atTime(8, 0), true), new Review(MONDAY.minusDays(9).atTime(8, 1), false)),
                SUBJECTS, MONDAY, 60);

        assertThat(r.weekdays().get(0).days()).isEqualTo(4);
        assertThat(r.lengths().get(2).postureScore()).isEqualTo(85);
        assertThat(r.lengths().get(4).postureScore()).isEqualTo(70);
        assertThat(r.subjects().get(0).name()).isEqualTo("수학");
        assertThat(r.issues().get(0).code()).isEqualTo("FORWARD_HEAD");
        assertThat(r.weeks()).hasSize(5);
        assertThat(r.weeks().get(4).current()).isTrue();
        assertThat(r.weeks().get(3).quizPercent()).isEqualTo(90);
        assertThat(r.weeks().get(2).recallPercent()).isEqualTo(50);
        assertThat(r.weekly().start()).isEqualTo(MONDAY.minusWeeks(1));
        assertThat(r.weekly().bestDay()).isEqualTo("화"); // 화·목 110분 동점이면 앞선 요일
        assertThat(r.weekly().topSubject()).isEqualTo("수학");

        assertThat(r.insights()).extracting(Insight::title).contains(
                "주로 21~23시에 공부해요",
                "9시대 집중률이 95%로 가장 높아요",
                "60분이 넘으면 자세 점수가 15점 떨어져요",
                "영어 공부가 지난 4주보다 100% 줄었어요");
        assertThat(r.insights()).hasSizeLessThanOrEqualTo(6);
    }

    @Test
    void 기록이_없으면_인사이트도_없다() {
        Report r = LearningAnalytics.analyze(List.of(), List.of(), List.of(), Map.of(), MONDAY, 60);
        assertThat(r.hasData()).isFalse();
        assertThat(r.insights()).isEmpty();
        assertThat(r.weekly().changePercent()).isNull();
        assertThat(r.weekly().bestDay()).isNull();
    }

    @Test
    void 지난주_리포트_알림_문구() {
        var w = LearningAnalytics.weekly(List.of(
                        session(MONDAY.minusDays(5).atTime(20, 0), 100, 95, 82, 1L),
                        session(MONDAY.minusDays(12).atTime(20, 0), 90, 80, 80, 1L)),
                List.of(), List.of(), SUBJECTS, MONDAY.minusWeeks(1), 60);
        assertThat(w.changePercent()).isEqualTo(19);
        var n = AnalyticsService.notification(7L, w);
        assertThat(n.title()).isEqualTo("📊 지난주 1시간 35분 공부 (+19%)");
        assertThat(n.body()).startsWith("1일 공부 · 가장 많이 한 날 수요일 · 자세 82점");
    }
}
