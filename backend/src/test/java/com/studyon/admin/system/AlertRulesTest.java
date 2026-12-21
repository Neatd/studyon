package com.studyon.admin.system;

import com.studyon.admin.system.AlertRules.Rule;
import com.studyon.admin.system.AlertState.Kind;
import com.studyon.admin.system.SystemMonitor.Sample;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;

class AlertRulesTest {

    static final LocalDateTime T = LocalDateTime.of(2026, 12, 21, 20, 0);

    static Sample sample(int i, long requests, long errors, Integer slo, int heapMb, int dbPending, long loginFailures) {
        return new Sample(T.plusMinutes(i), requests, errors, 0, 50, slo, heapMb, 5, 1, dbPending, 0, 0, loginFailures, 0);
    }

    static List<Sample> minutes(IntFunction<Sample> f) {
        List<Sample> out = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            out.add(f.apply(i));
        }
        return out;
    }

    @Test
    void 평소에는_울리지_않는다() {
        assertThat(AlertRules.evaluate(minutes(i -> sample(i, 100, 0, 98, 200, 0, 1)), 525)).isEmpty();
        assertThat(AlertRules.evaluate(List.of(), 525)).isEmpty();
    }

    @Test
    void 오류는_건수와_비율을_둘_다_넘어야_울린다() {
        // 10건이지만 2% → 조용
        assertThat(AlertRules.evaluate(minutes(i -> sample(i, 100, 2, 98, 200, 0, 0)), 525)).isEmpty();
        // 요청 1건에 오류 1건 → 건수가 적어 조용
        assertThat(AlertRules.evaluate(List.of(sample(0, 1, 1, 0, 200, 0, 0)), 525)).isEmpty();
        // 60건 중 6건(10%) → 울림
        Map<Rule, String> firing = AlertRules.evaluate(minutes(i -> sample(i, 12, i < 3 ? 2 : 0, 98, 200, 0, 0)), 525);
        assertThat(firing).containsOnlyKeys(Rule.SERVER_ERRORS);
        assertThat(firing.get(Rule.SERVER_ERRORS)).isEqualTo("최근 5분 동안 요청 60건 중 6건이 5xx");
    }

    @Test
    void 응답_지연은_요청이_충분할_때만() {
        assertThat(AlertRules.evaluate(minutes(i -> sample(i, 20, 0, 85, 200, 0, 0)), 525))
                .containsEntry(Rule.SLOW_RESPONSES, "최근 5분 동안 300ms 안에 끝난 요청이 85% (목표 95%)");
        assertThat(AlertRules.evaluate(minutes(i -> sample(i, 8, 0, 50, 200, 0, 0)), 525)).isEmpty();
    }

    @Test
    void DB_대기_힙_로그인_실패() {
        Map<Rule, String> firing = AlertRules.evaluate(
                minutes(i -> sample(i, 100, 0, 98, i >= 2 ? 500 : 200, i % 2 == 0 ? 1 : 0, 12)), 525);
        assertThat(firing).containsOnlyKeys(Rule.DB_WAIT, Rule.HEAP, Rule.LOGIN_FAILURES);
        assertThat(firing.get(Rule.HEAP)).isEqualTo("힙 500MB / 525MB 가 3분째 90% 이상");
        // 힙은 2분만 높으면 GC 로 내려갈 수 있어 조용
        assertThat(AlertRules.evaluate(minutes(i -> sample(i, 100, 0, 98, i >= 3 ? 500 : 200, 0, 0)), 525)).isEmpty();
    }

    @Test
    void 같은_장애는_처음_한번_한시간마다_한번_풀리면_한번() {
        AlertState state = new AlertState();
        Map<Rule, String> firing = Map.of(Rule.DB_WAIT, "x");
        assertThat(state.update(firing, T)).extracting(AlertState.Change::kind).containsExactly(Kind.FIRED);
        assertThat(state.update(firing, T.plusMinutes(10))).isEmpty();
        assertThat(state.update(firing, T.plusMinutes(61))).extracting(AlertState.Change::kind).containsExactly(Kind.STILL_FIRING);
        var resolved = state.update(Map.of(), T.plusMinutes(70));
        assertThat(resolved).extracting(AlertState.Change::kind).containsExactly(Kind.RESOLVED);
        assertThat(resolved.get(0).since()).isEqualTo(T);
        assertThat(state.update(Map.of(), T.plusMinutes(71))).isEmpty();
        assertThat(state.active()).isEmpty();
    }
}
