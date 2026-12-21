package com.studyon.analytics;

import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 학습 분석 API 와 월요일 주간 리포트 알림 */
class AnalyticsApiTest extends IntegrationTest {

    @Autowired
    AnalyticsService analyticsService;
    @Autowired
    java.time.Clock clock;

    @Test
    void 기록이_없으면_빈_리포트() throws Exception {
        String bearer = bearerOf("an-empty@studyon.dev", "빈리포트");
        mockMvc.perform(get("/api/analytics/me").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessions").value(0))
                .andExpect(jsonPath("$.hours", hasSize(24)))
                .andExpect(jsonPath("$.heatmap.minutes", hasSize(7)))
                .andExpect(jsonPath("$.weeks", hasSize(5)))
                .andExpect(jsonPath("$.insights", hasSize(0)));
    }

    @Test
    void 지난주_기록으로_리포트를_만들고_월요일_알림을_보낸다() throws Exception {
        String bearer = bearerOf("an-week@studyon.dev", "분석러");
        String idle = bearerOf("an-idle@studyon.dev", "쉬는사람");
        LocalDate lastMonday = LocalDate.now(clock).with(DayOfWeek.MONDAY).minusWeeks(1);
        record(bearer, lastMonday.plusDays(2), 20, 100, 95);  // 지난주 수요일 20시
        record(bearer, lastMonday.minusDays(5), 20, 90, 80);  // 그 전주 수요일

        mockMvc.perform(get("/api/analytics/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.sessions").value(2))
                .andExpect(jsonPath("$.weekly.focusMinutes").value(95))
                .andExpect(jsonPath("$.weekly.previousFocusMinutes").value(80))
                .andExpect(jsonPath("$.weekly.changePercent").value(19))
                .andExpect(jsonPath("$.weekly.bestDay").value("수"))
                .andExpect(jsonPath("$.hours[20].focusMinutes").value(110))
                .andExpect(jsonPath("$.insights[0].title").value("주로 20~22시에 공부해요"));

        analyticsService.sendWeeklyReports();
        mockMvc.perform(get("/api/notifications").header("Authorization", bearer))
                .andExpect(jsonPath("$.content[0].type").value("WEEKLY_REPORT"))
                .andExpect(jsonPath("$.content[0].title").value("📊 지난주 1시간 35분 공부 (+19%)"))
                .andExpect(jsonPath("$.content[0].link").value("/report"));
        mockMvc.perform(get("/api/notifications").header("Authorization", idle))
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    /** day 의 hour 시에 시작한 minutes 분짜리 세션 (집중 focus 분) */
    private void record(String bearer, LocalDate day, int hour, int minutes, int focus) throws Exception {
        ZoneId zone = clock.getZone();
        var start = day.atTime(hour, 0).atZone(zone).toInstant();
        var end = start.plusSeconds(minutes * 60L);
        mockMvc.perform(post("/api/study-logs").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startedAt":"%s","endedAt":"%s","focusSeconds":%d,"postureWarnings":0}
                                """.formatted(start, end, focus * 60)))
                .andExpect(status().isCreated());
    }
}
