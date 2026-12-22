package com.studyon.admin.product;

import com.studyon.admin.product.ProductMetrics.Activity;
import com.studyon.admin.product.ProductMetrics.Cohort;
import com.studyon.admin.product.ProductMetrics.FeatureUse;
import com.studyon.admin.product.ProductMetrics.Report;
import com.studyon.admin.product.ProductMetrics.Signup;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.studyon.admin.product.ActivityFeature.FOCUS;
import static com.studyon.admin.product.ActivityFeature.NOTEBOOK;
import static com.studyon.admin.product.ActivityFeature.VISIT;
import static org.assertj.core.api.Assertions.assertThat;

class ProductMetricsTest {

    /** 수요일. 이번 주 월요일은 12/21 */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

    private final List<Signup> signups = new ArrayList<>();
    private final List<Activity> activities = new ArrayList<>();

    private void join(long id, LocalDate day) {
        signups.add(new Signup(id, day));
        visit(id, day);
    }

    private void visit(long id, LocalDate day) {
        activities.add(new Activity(id, day, VISIT));
    }

    private void use(long id, LocalDate day, ActivityFeature f) {
        visit(id, day);
        activities.add(new Activity(id, day, f));
    }

    @Test
    void 활성_회원과_고착도() {
        visit(1, TODAY);
        visit(2, TODAY.minusDays(3));
        visit(3, TODAY.minusDays(20));
        visit(3, TODAY.minusDays(30)); // 28일 밖
        visit(1, TODAY.minusDays(1));

        Report r = ProductMetrics.compute(TODAY, signups, activities);

        assertThat(r.overview().dau()).isEqualTo(1);
        assertThat(r.overview().wau()).isEqualTo(2);
        assertThat(r.overview().mau()).isEqualTo(3);
        // 28일 동안 활성 4번 / 28 / MAU 3
        assertThat(r.overview().stickiness()).isEqualTo(0.048);
        assertThat(r.daily()).hasSize(28);
        assertThat(r.daily().getLast().date()).isEqualTo(TODAY);
        assertThat(r.daily().getLast().active()).isEqualTo(1);
    }

    @Test
    void 퍼널은_2주를_다_지낸_가입자만_센다() {
        LocalDate d = TODAY.minusDays(20);
        join(1, d);                                // 가입만
        join(2, d);
        use(2, d.plusDays(2), FOCUS);              // 첫 집중 + 다시 옴
        join(3, d);
        use(3, d, FOCUS);                          // 가입한 날 집중
        visit(3, d.plusDays(9));                   // 2주차
        join(4, d);
        use(4, d.plusDays(8), FOCUS);              // 7일 넘어서 첫 집중 → 세지 않음, 2주차는 옴
        join(5, TODAY.minusDays(5));               // 아직 2주가 안 됨 → 제외
        join(6, TODAY.minusDays(60));              // 너무 오래됨 → 제외

        var steps = ProductMetrics.compute(TODAY, signups, activities).funnel().steps();

        assertThat(steps).extracting(s -> s.members()).containsExactly(4L, 2L, 1L, 2L);
        assertThat(steps.get(1).rate()).isEqualTo(0.5);
        assertThat(steps.get(3).rate()).isEqualTo(0.5);
    }

    @Test
    void 재방문표는_가입한_주별로_k주_뒤에_온_비율이고_오지_않은_주는_비운다() {
        LocalDate threeWeeksAgo = LocalDate.of(2026, 11, 30); // 월요일
        join(1, threeWeeksAgo);
        join(2, threeWeeksAgo.plusDays(2));
        visit(1, threeWeeksAgo.plusDays(8));     // 1주 뒤
        visit(1, threeWeeksAgo.plusDays(22));    // 3주 뒤 (이번 주, 진행 중)
        visit(2, threeWeeksAgo.plusDays(15));    // 2주 뒤
        join(3, TODAY);

        List<Cohort> cohorts = ProductMetrics.compute(TODAY, signups, activities).cohorts();

        assertThat(cohorts).hasSize(8);
        Cohort c = cohorts.get(4);
        assertThat(c.weekStart()).isEqualTo(threeWeeksAgo);
        assertThat(c.size()).isEqualTo(2);
        assertThat(c.rates().subList(0, 4)).containsExactly(1.0, 0.5, 0.5, 0.5);
        assertThat(c.rates().subList(4, 8)).containsOnlyNulls();
        assertThat(c.partialWeek()).isEqualTo(3);

        Cohort thisWeek = cohorts.getLast();
        assertThat(thisWeek.weekStart()).isEqualTo(LocalDate.of(2026, 12, 21));
        assertThat(thisWeek.rates().getFirst()).isEqualTo(1.0);
        assertThat(thisWeek.partialWeek()).isZero();
        // 가입자가 없는 주는 비율 대신 빈칸
        assertThat(cohorts.getFirst().size()).isZero();
        assertThat(cohorts.getFirst().rates()).containsOnlyNulls();
    }

    @Test
    void 기능별_사용은_최근_7일_활성_회원_중_비율과_그_전_7일() {
        use(1, TODAY, NOTEBOOK);
        use(2, TODAY.minusDays(6), NOTEBOOK);
        use(3, TODAY.minusDays(1), FOCUS);
        visit(4, TODAY);
        use(5, TODAY.minusDays(10), NOTEBOOK);   // 그 전 7일

        List<FeatureUse> f = ProductMetrics.compute(TODAY, signups, activities).features();

        assertThat(f).extracting(FeatureUse::feature).doesNotContain(VISIT);
        FeatureUse notebook = f.stream().filter(x -> x.feature() == NOTEBOOK).findFirst().orElseThrow();
        assertThat(notebook.members()).isEqualTo(2);
        assertThat(notebook.share()).isEqualTo(0.5);
        assertThat(notebook.previousMembers()).isEqualTo(1);
        assertThat(notebook.label()).isEqualTo("AI 노트북");
    }

    @Test
    void 경로로_기능을_정한다() {
        assertThat(ActivityFeature.of("POST", "/api/study-logs")).contains(FOCUS);
        assertThat(ActivityFeature.of("GET", "/api/study-logs/me")).isEmpty();
        assertThat(ActivityFeature.of("POST", "/api/studies/7/together/join")).contains(ActivityFeature.TOGETHER);
        assertThat(ActivityFeature.of("POST", "/api/notebooks/3/quizzes")).contains(ActivityFeature.REVIEW);
        assertThat(ActivityFeature.of("POST", "/api/flashcards/9/review")).contains(ActivityFeature.REVIEW);
        assertThat(ActivityFeature.of("POST", "/api/notebooks/3/messages")).contains(NOTEBOOK);
        assertThat(ActivityFeature.of("POST", "/api/studies/7/members")).contains(ActivityFeature.STUDY);
        assertThat(ActivityFeature.of("PATCH", "/api/planner/plans/1")).contains(ActivityFeature.PLAN);
        assertThat(ActivityFeature.of("POST", "/api/notifications/read-all")).isEmpty();
        assertThat(ActivityFeature.of("POST", "/api/studies-fake")).isEmpty();
    }

    @Test
    void 기록을_읽기_시작하는_날은_가장_오래된_재방문표_주의_월요일() {
        assertThat(ProductMetrics.since(TODAY)).isEqualTo(LocalDate.of(2026, 11, 2));
    }
}
