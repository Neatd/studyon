package com.studyon.admin.system;

import com.studyon.support.IntegrationTest;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminSystemApiTest extends IntegrationTest {

    @Autowired
    MeterRegistry registry;

    @Test
    void 설정한_응답시간_목표_버킷이_HTTP_타이머에_붙는다() {
        // application.yml 의 management.metrics.distribution.slo 가 실제로 적용되는지 (안 되면 "300ms 안" 이 항상 0%)
        Timer t = Timer.builder("http.server.requests")
                .tags("method", "GET", "uri", "/test/slo", "status", "200", "outcome", "SUCCESS")
                .register(registry);
        t.record(Duration.ofMillis(50));
        t.record(Duration.ofMillis(500));
        assertThat(SystemMonitor.withinSlo(t)).isEqualTo(1);
    }

    @Test
    void 운영자만_시스템_상태를_본다() throws Exception {
        String admin = bearerOf("admin@studyon.dev", "운영자");
        String member = bearerOf("sys-member@studyon.dev", "일반회원");
        mockMvc.perform(get("/api/admin/system").header("Authorization", member)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/system").param("minutes", "360").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current.sloMs").value(300))
                .andExpect(jsonPath("$.current.heapMaxMb").isNumber())
                .andExpect(jsonPath("$.samples").isArray())
                .andExpect(jsonPath("$.endpoints").isArray())
                .andExpect(jsonPath("$.caches").isArray());
    }
}
