package com.studyon.planner;

import com.studyon.planner.StudyPlanner.Block;
import com.studyon.planner.StudyPlanner.Day;
import com.studyon.planner.StudyPlanner.ExamIn;
import com.studyon.planner.StudyPlanner.Input;
import com.studyon.planner.StudyPlanner.Kind;
import com.studyon.planner.StudyPlanner.Plan;
import com.studyon.planner.StudyPlanner.SubjectIn;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StudyPlannerTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    static final SubjectIn DB = new SubjectIn(1L, "데이터베이스", "#4f46e5", 10 * 3600); // 최근에 많이 함
    static final SubjectIn OS = new SubjectIn(2L, "운영체제", "#10b981", 2 * 3600);
    static final SubjectIn EN = new SubjectIn(3L, "영어", "#f59e0b", 0);

    static Plan plan(int dailyMinutes, List<ExamIn> exams, long dueCards) {
        return StudyPlanner.plan(new Input(TODAY, dailyMinutes, List.of(DB, OS, EN), exams, dueCards));
    }

    static Block study(Day day, String subject) {
        return day.blocks().stream().filter(b -> b.kind() == Kind.STUDY && b.subject().equals(subject)).findFirst().orElse(null);
    }

    @Test
    void 시험이_가까운_과목이_최근에_많이_했더라도_가장_많은_시간을_받는다() {
        Plan p = plan(120, List.of(new ExamIn("DB 기말", TODAY.plusDays(3), 1L), new ExamIn("OS 중간", TODAY.plusDays(10), 2L)), 0);

        Day first = p.days().getFirst();
        assertThat(study(first, "데이터베이스").minutes()).isGreaterThan(study(first, "운영체제").minutes());
        assertThat(study(first, "데이터베이스").task()).contains("D-3");
        assertThat(p.headline()).contains("DB 기말 D-3");
    }

    @Test
    void 시험_날에는_시험_블록을_넣고_그_과목은_공부하지_않으며_전날은_총정리() {
        Plan p = plan(120, List.of(new ExamIn("DB 기말", TODAY.plusDays(3), 1L)), 0);

        Day examDay = p.days().get(3);
        assertThat(examDay.blocks()).anyMatch(b -> b.kind() == Kind.EXAM && b.task().contains("DB 기말"));
        assertThat(study(examDay, "데이터베이스")).isNull();
        assertThat(examDay.studyMinutes()).isLessThanOrEqualTo(60);
        assertThat(study(p.days().get(2), "데이터베이스").task()).contains("총정리");
    }

    @Test
    void 하루_목표를_넘지_않고_25분_단위이며_하루_최대_3과목() {
        Plan p = plan(100, List.of(), 5);

        assertThat(p.days()).hasSize(7);
        for (Day day : p.days()) {
            assertThat(day.studyMinutes()).isLessThanOrEqualTo(100);
            assertThat(day.blocks().stream().filter(b -> b.kind() == Kind.STUDY)).hasSizeLessThanOrEqualTo(3)
                    .allMatch(b -> b.minutes() % 25 == 0 && b.minutes() >= 25);
            assertThat(day.blocks()).anyMatch(b -> b.kind() == Kind.REVIEW && b.minutes() == 15);
        }
        assertThat(p.days().getFirst().blocks()).anyMatch(b -> b.task().contains("5장"));
    }

    @Test
    void 시험이_없으면_고르게_나누되_최근에_덜_한_과목을_먼저_둔다() {
        Plan p = plan(75, List.of(), 0);
        assertThat(p.days().getFirst().blocks().getFirst().subject()).isEqualTo("영어");
        int en = p.days().stream().mapToInt(d -> study(d, "영어") == null ? 0 : study(d, "영어").minutes()).sum();
        int db = p.days().stream().mapToInt(d -> study(d, "데이터베이스") == null ? 0 : study(d, "데이터베이스").minutes()).sum();
        assertThat(en).isGreaterThanOrEqualTo(db);
        assertThat(p.headline()).contains("시험 일정이 없어");
    }

    @Test
    void 과목이_없어도_계획은_나오고_저장_형식으로_그대로_읽힌다() {
        Plan empty = StudyPlanner.plan(new Input(TODAY, 90, List.of(), List.of(), 0));
        assertThat(empty.days().getFirst().blocks().getFirst().task()).contains("과목을 추가하면");

        Plan p = plan(120, List.of(new ExamIn("DB 기말", TODAY.plusDays(3), 1L)), 3);
        assertThat(PlanCodec.read(PlanCodec.write(p))).contains(p);
        assertThat(PlanCodec.read("엉뚱한 글")).isEmpty();
    }
}
