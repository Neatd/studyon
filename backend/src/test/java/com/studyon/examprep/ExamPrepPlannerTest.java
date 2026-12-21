package com.studyon.examprep;

import com.studyon.examprep.ExamPrepPlanner.ConceptIn;
import com.studyon.examprep.ExamPrepPlanner.Day;
import com.studyon.examprep.ExamPrepPlanner.Input;
import com.studyon.examprep.ExamPrepPlanner.Kind;
import com.studyon.examprep.ExamPrepPlanner.MockIn;
import com.studyon.examprep.ExamPrepPlanner.Plan;
import com.studyon.examprep.ExamPrepPlanner.Task;
import com.studyon.quiz.mastery.ConceptMastery.Level;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ExamPrepPlannerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);
    private static final List<ConceptIn> CONCEPTS = List.of(
            new ConceptIn("트랜잭션 격리", 30, Level.WEAK, TODAY.minusDays(2)),
            new ConceptIn("인덱스", 55, Level.WEAK, TODAY),
            new ConceptIn("정규화", 70, Level.LEARNING, TODAY.minusDays(1)),
            new ConceptIn("조인", 90, Level.MASTERED, TODAY.minusDays(3)));

    private static Plan plan(int daysLeft, List<ConceptIn> concepts, List<String> untested, List<MockIn> mocks, boolean drilled) {
        return ExamPrepPlanner.plan(new Input(TODAY, TODAY.plusDays(daysLeft), concepts, untested, 0, 0, drilled, mocks));
    }

    private static List<Integer> mockDDays(Plan p) {
        return p.days().stream().filter(d -> d.tasks().stream().anyMatch(t -> t.kind() == Kind.MOCK_EXAM))
                .map(d -> (int) d.dDay()).toList();
    }

    private static Task task(Day day, Kind kind) {
        return day.tasks().stream().filter(t -> t.kind() == kind).findFirst().orElse(null);
    }

    @Test
    void 준비도는_숙련도_평균이고_확인_안_한_개념은_40퍼센트로_센다() {
        assertThat(ExamPrepPlanner.readiness(CONCEPTS, List.of("뷰", "트리거", "커서", "락"))).isEqualTo(51); // 405 / 8
        assertThat(ExamPrepPlanner.readiness(List.of(), List.of("뷰"))).isNull();
    }

    @Test
    void 모의고사는_처음이면_오늘_그리고_14_7_3일_전() {
        Plan p = plan(16, CONCEPTS, List.of(), List.of(), false);
        assertThat(mockDDays(p)).containsExactly(16, 7, 3);
        assertThat(p.days()).hasSize(17);
        assertThat(task(p.days().get(15), Kind.FINAL_REVIEW)).isNotNull();
        assertThat(task(p.days().get(16), Kind.EXAM_DAY)).isNotNull();
        assertThat(p.headline()).isEqualTo("D-16 · 준비도 61% · 약점 2개(트랜잭션 격리, 인덱스)부터 잡아요");
    }

    @Test
    void 이미_본_모의고사와_3일_안이면_건너뛰고_오늘_본_것은_완료로() {
        Plan p = plan(5, CONCEPTS, List.of(), List.of(new MockIn(1, TODAY, true)), false);
        assertThat(mockDDays(p)).containsExactly(5); // D-3 은 오늘(D-5)과 2일 차이라 건너뜀
        Task today = task(p.days().get(0), Kind.MOCK_EXAM);
        assertThat(today.round()).isEqualTo(1);
        assertThat(today.done()).isTrue();
        assertThat(task(p.days().get(0), Kind.WEAK_DRILL)).as("모의고사 날은 쉬어 간다").isNull();
    }

    @Test
    void 약점은_매일_익히는_중은_이틀_숙련은_6일마다_처음_보는_개념은_앞쪽부터() {
        Plan p = plan(20, CONCEPTS, List.of("뷰", "트리거", "커서", "락"), List.of(new MockIn(1, TODAY.minusDays(1), true)), true);
        Day today = p.days().get(0);
        assertThat(task(today, Kind.NEW_CONCEPTS).concepts()).containsExactly("뷰", "트리거", "커서");
        // 인덱스는 오늘 이미 풀었지만 오늘 몫으로 남아 완료 표시, 정규화(익히는 중)는 어제 봐서 내일
        Task drill = task(today, Kind.WEAK_DRILL);
        assertThat(drill.concepts()).containsExactly("트랜잭션 격리", "인덱스");
        assertThat(drill.done()).isTrue();
        Day tomorrow = p.days().get(1);
        assertThat(task(tomorrow, Kind.NEW_CONCEPTS).concepts()).containsExactly("락");
        assertThat(task(tomorrow, Kind.WEAK_DRILL).concepts()).containsExactly("트랜잭션 격리", "인덱스", "정규화");
        assertThat(task(tomorrow, Kind.WEAK_DRILL).done()).isFalse();
        // 조인(숙련)은 3일 전에 봤으니 3일 뒤부터 대상이지만, 그날은 더 약한 개념 3개로 차서 그다음 날
        assertThat(task(p.days().get(2), Kind.WEAK_DRILL).concepts()).doesNotContain("조인");
        assertThat(task(p.days().get(3), Kind.WEAK_DRILL).concepts()).containsExactly("트랜잭션 격리", "인덱스", "정규화");
        assertThat(task(p.days().get(4), Kind.WEAK_DRILL).concepts()).containsExactly("트랜잭션 격리", "인덱스", "조인");
    }

    @Test
    void 확인한_개념이_없으면_진단_모의고사부터_30일까지만_보여준다() {
        Plan p = plan(40, List.of(), List.of(), List.of(), false);
        assertThat(p.readiness()).isNull();
        assertThat(p.headline()).isEqualTo("D-40 · 진단 모의고사로 지금 실력부터 확인해요");
        assertThat(p.days()).hasSize(30);
        assertThat(task(p.days().get(0), Kind.MOCK_EXAM).title()).isEqualTo("진단 모의고사 1회 (15문제)");
    }

    @Test
    void 시험날과_지난_시험() {
        assertThat(plan(0, CONCEPTS, List.of(), List.of(), false).days().get(0).tasks())
                .extracting(Task::kind).containsExactly(Kind.EXAM_DAY);
        assertThat(plan(-1, CONCEPTS, List.of(), List.of(), false).days()).isEmpty();
    }
}
