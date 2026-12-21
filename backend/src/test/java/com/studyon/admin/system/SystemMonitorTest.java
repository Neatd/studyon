package com.studyon.admin.system;

import com.studyon.admin.system.SystemMonitor.Sample;
import com.studyon.admin.system.SystemMonitor.Snapshot;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class SystemMonitorTest {

    final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    final SystemMonitor monitor = new SystemMonitor(registry, Clock.systemDefaultZone());

    Timer http(String method, String uri, String status) {
        return Timer.builder("http.server.requests")
                .tags("method", method, "uri", uri, "status", status, "outcome", status.startsWith("2") ? "SUCCESS" : "ERROR")
                .serviceLevelObjectives(Duration.ofMillis(100), Duration.ofMillis(300), Duration.ofSeconds(1))
                .register(registry);
    }

    @Test
    void 일분마다_요청_오류_응답시간_SLO_비율을_변화량으로_남긴다() {
        monitor.sample(); // 기준점
        Timer ok = http("GET", "/api/analytics/me", "200");
        ok.record(Duration.ofMillis(50));
        ok.record(Duration.ofMillis(250));
        ok.record(Duration.ofMillis(900));
        http("POST", "/api/study-logs", "500").record(Duration.ofMillis(100));
        http("GET", "/actuator/prometheus", "200").record(Duration.ofMillis(5)); // 운영 엔드포인트는 빼고 센다
        http("POST", "/api/notebooks/{notebookId}/messages/stream", "200").record(Duration.ofSeconds(8)); // 스트리밍은 목표에서 제외
        monitor.sample();

        Snapshot s = monitor.snapshot(60);
        assertThat(s.samples()).hasSize(1);
        Sample m = s.samples().get(0);
        assertThat(m.requests()).isEqualTo(4);
        assertThat(m.serverErrors()).isEqualTo(1);
        assertThat(m.meanMs()).isEqualTo(325);          // (50+250+900+100)/4
        assertThat(m.withinSloPercent()).isEqualTo(75); // 300ms 안: 50, 250, 100
        assertThat(s.current().sloMs()).isEqualTo(300);

        // 엔드포인트: 서버가 쓴 총 시간이 큰 순
        assertThat(s.endpoints().get(0).uri()).endsWith("/stream"); // 표에는 남는다
        assertThat(s.endpoints().get(1).uri()).isEqualTo("/api/analytics/me");
        assertThat(s.endpoints().get(1).maxMs()).isEqualTo(900);
        assertThat(s.endpoints().get(1).withinSloPercent()).isEqualTo(66);
        assertThat(s.endpoints().get(2).serverErrors()).isEqualTo(1);

        // 다음 1분에 요청이 없으면 0건, 평균은 비움
        monitor.sample();
        Sample idle = monitor.snapshot(60).samples().get(1);
        assertThat(idle.requests()).isZero();
        assertThat(idle.meanMs()).isNull();
    }

    @Test
    void 긴_구간은_묶어서_점_수를_줄인다() {
        java.util.List<Sample> many = new java.util.ArrayList<>();
        for (int i = 0; i < 240; i++) {
            many.add(new Sample(java.time.LocalDateTime.of(2026, 12, 21, 0, 0).plusMinutes(i), 10, i % 2, 0, 100 + i % 2 * 100, 90,
                    200, 10, 1, 0, 0, 0, 0, 0));
        }
        var out = SystemMonitor.downsample(many, 120);
        assertThat(out).hasSize(120);
        assertThat(out.get(0).requests()).isEqualTo(20);
        assertThat(out.get(0).serverErrors()).isEqualTo(1);
        assertThat(out.get(0).meanMs()).isEqualTo(150);
    }
}
