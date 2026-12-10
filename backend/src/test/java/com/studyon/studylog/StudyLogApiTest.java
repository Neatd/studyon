package com.studyon.studylog;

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

class StudyLogApiTest extends IntegrationTest {

    @Test
    @DisplayName("학습 기록을 저장하면 오늘 요약과 주간 랭킹에 반영된다")
    void recordAndSummarize() throws Exception {
        String bearer = bearerOf("log@test.com", "기록왕");
        Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant start = end.minus(30, ChronoUnit.MINUTES);

        mockMvc.perform(post("/api/study-logs")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startedAt":"%s","endedAt":"%s","focusSeconds":1500,"postureWarnings":3}
                                """.formatted(start, end)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.focusSeconds").value(1500));

        mockMvc.perform(get("/api/study-logs/me/summary").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.todayFocusSeconds").value(1500))
                .andExpect(jsonPath("$.todayPostureWarnings").value(3))
                .andExpect(jsonPath("$.daily.length()").value(7));

        mockMvc.perform(get("/api/rankings/members").param("period", "WEEK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("기록왕"))
                .andExpect(jsonPath("$[0].rank").value(1));
    }

    @Test
    @DisplayName("세션 시간보다 긴 집중 시간은 거부한다 (랭킹 조작 방지)")
    void rejectInvalidLog() throws Exception {
        String bearer = bearerOf("cheat@test.com", "치터");
        Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant start = end.minus(10, ChronoUnit.MINUTES);

        mockMvc.perform(post("/api/study-logs")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startedAt":"%s","endedAt":"%s","focusSeconds":36000,"postureWarnings":0}
                                """.formatted(start, end)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STUDY_LOG"));
    }

    @Test
    @DisplayName("가입하지 않은 스터디로는 기록할 수 없고, 화상방 토큰도 받을 수 없다")
    void studyMembershipRequired() throws Exception {
        String leader = bearerOf("vl@test.com", "리더");
        String outsider = bearerOf("vo@test.com", "외부인");
        Long studyId = createStudy(leader, "화상 스터디", 4);

        mockMvc.perform(post("/api/studies/{id}/video-token", studyId).header("Authorization", outsider))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));

        mockMvc.perform(post("/api/studies/{id}/video-token", studyId).header("Authorization", leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomName").value("study-" + studyId))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }
}
