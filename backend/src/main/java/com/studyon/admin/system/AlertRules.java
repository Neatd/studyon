package com.studyon.admin.system;

import com.studyon.admin.system.SystemMonitor.Sample;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 장애 알림 규칙 (순수 함수: 최근 1분 샘플들 → 지금 울려야 하는 규칙과 설명).
 * 한두 번 튀는 값에 울리지 않도록 "최근 5분" 또는 "연속 3분"으로 본다.
 */
public final class AlertRules {

    /** 최근 몇 분을 볼지 */
    public static final int WINDOW = 5;

    public enum Rule {
        SERVER_ERRORS("5xx 오류 증가"),
        SLOW_RESPONSES("응답 지연"),
        DB_WAIT("DB 커넥션 대기"),
        HEAP("메모리 부족 위험"),
        LOGIN_FAILURES("로그인 실패 급증");

        private final String label;

        Rule(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private AlertRules() {
    }

    /** @param samples 시간순 1분 샘플 (뒤가 최신). heapMaxMb 는 0 이면 메모리 규칙을 건너뛴다 */
    public static Map<Rule, String> evaluate(List<Sample> samples, int heapMaxMb) {
        Map<Rule, String> firing = new EnumMap<>(Rule.class);
        List<Sample> recent = samples.subList(Math.max(0, samples.size() - WINDOW), samples.size());
        if (recent.isEmpty()) {
            return firing;
        }
        long requests = recent.stream().mapToLong(Sample::requests).sum();

        // 1) 5xx: 5분 동안 5건 이상이면서 요청의 5% 이상 (요청이 적을 때 1~2건에 울리지 않게)
        long errors = recent.stream().mapToLong(Sample::serverErrors).sum();
        if (errors >= 5 && errors * 100 >= requests * 5) {
            firing.put(Rule.SERVER_ERRORS, "최근 " + recent.size() + "분 동안 요청 " + requests + "건 중 " + errors + "건이 5xx");
        }

        // 2) 응답 목표(300ms) 안에 끝난 비율이 90% 아래 (요청이 50건 이상일 때만)
        double weighted = 0;
        long counted = 0;
        for (Sample s : recent) {
            if (s.withinSloPercent() != null) {
                weighted += (double) s.withinSloPercent() * s.requests();
                counted += s.requests();
            }
        }
        if (counted >= 50 && weighted / counted < 90) {
            firing.put(Rule.SLOW_RESPONSES, "최근 " + recent.size() + "분 동안 " + SystemMonitor.SLO.toMillis() + "ms 안에 끝난 요청이 "
                    + Math.round(weighted / counted) + "% (목표 95%)");
        }

        // 3) DB 커넥션을 기다리는 요청이 5분 중 3분 이상
        long waitingMinutes = recent.stream().filter(s -> s.dbPending() > 0).count();
        if (waitingMinutes >= 3) {
            firing.put(Rule.DB_WAIT, "최근 " + recent.size() + "분 중 " + waitingMinutes + "분 동안 DB 커넥션 대기");
        }

        // 4) 힙이 최대의 90% 이상인 상태가 연속 3분 (GC 후에도 안 내려가는 것)
        if (heapMaxMb > 0 && recent.size() >= 3) {
            List<Sample> last3 = recent.subList(recent.size() - 3, recent.size());
            if (last3.stream().allMatch(s -> s.heapUsedMb() * 100 >= heapMaxMb * 90)) {
                firing.put(Rule.HEAP, "힙 " + last3.get(2).heapUsedMb() + "MB / " + heapMaxMb + "MB 가 3분째 90% 이상");
            }
        }

        // 5) 로그인 실패가 5분에 50건 이상 (무차별 대입 의심)
        long loginFailures = recent.stream().mapToLong(Sample::loginFailures).sum();
        if (loginFailures >= 50) {
            firing.put(Rule.LOGIN_FAILURES, "최근 " + recent.size() + "분 동안 로그인 실패 " + loginFailures + "건, 요청 제한 거부 "
                    + recent.stream().mapToLong(Sample::rateLimited).sum() + "건");
        }
        return firing;
    }
}
