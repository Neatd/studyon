package com.studyon.coach;

import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CoachApiTest extends IntegrationTest {

    @Test
    @DisplayName("학습 기록이 없으면 리포트를 만들 수 없다")
    void requiresData() throws Exception {
        String bearer = bearerOf("nodata@test.com", "새내기");
        mockMvc.perform(post("/api/coach/reports").header("Authorization", bearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COACH_NOT_ENOUGH_DATA"));
        mockMvc.perform(get("/api/coach/reports/latest").header("Authorization", bearer))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Gemini 키가 없으면 규칙 기반 리포트를 만들고, 하루 제한(테스트 2회)을 넘으면 429")
    void ruleBasedReportAndDailyLimit() throws Exception {
        String bearer = bearerOf("coach@test.com", "코치");
        Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        mockMvc.perform(post("/api/study-logs")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startedAt":"%s","endedAt":"%s","focusSeconds":1500,"postureWarnings":3,"postureScore":72,"postureIssues":{"HEAD_DOWN":3}}
                                """.formatted(end.minus(30, ChronoUnit.MINUTES), end)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/coach/reports").header("Authorization", bearer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("RULE"))
                .andExpect(jsonPath("$.headline").isNotEmpty())
                .andExpect(jsonPath("$.postureTips[0]").value(org.hamcrest.Matchers.containsString("거북목")))
                .andExpect(jsonPath("$.remainingToday").value(1));

        mockMvc.perform(post("/api/coach/reports").header("Authorization", bearer))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/coach/reports").header("Authorization", bearer))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("COACH_DAILY_LIMIT"));

        mockMvc.perform(get("/api/coach/reports/latest").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingToday").value(0));
    }
}
