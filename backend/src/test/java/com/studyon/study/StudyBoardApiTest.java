package com.studyon.study;

import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudyBoardApiTest extends IntegrationTest {

    @Test
    void 주간_목표를_정하면_멤버별_이번_주_공부_시간과_달성률을_많이_한_순으로_보여준다() throws Exception {
        String leader = bearerOf("board-leader@studyon.dev", "현황장");
        Long studyId = createStudy(leader, "현황 스터디", 5);
        String member = bearerOf("board-member@studyon.dev", "열공러");
        mockMvc.perform(post("/api/studies/" + studyId + "/members").header("Authorization", member))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/studies/" + studyId + "/weekly-goal").header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minutes\":60}"))
                .andExpect(status().isNoContent());

        record(member, 3600);  // 목표 60분 달성
        record(leader, 1800);  // 50%

        mockMvc.perform(get("/api/studies/" + studyId + "/board").header("Authorization", member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weeklyGoalMinutes").value(60))
                .andExpect(jsonPath("$.totalWeekSeconds").value(5400))
                .andExpect(jsonPath("$.achievedMembers").value(1))
                .andExpect(jsonPath("$.members", hasSize(2)))
                .andExpect(jsonPath("$.members[0].nickname").value("열공러"))
                .andExpect(jsonPath("$.members[0].goalPercent").value(100))
                .andExpect(jsonPath("$.members[0].todaySeconds").value(3600))
                .andExpect(jsonPath("$.members[1].goalPercent").value(50))
                .andExpect(jsonPath("$.members[1].role").value("LEADER"));

        mockMvc.perform(get("/api/studies/" + studyId)).andExpect(jsonPath("$.weeklyGoalMinutes").value(60));
    }

    @Test
    void 주간_목표는_스터디장만_정할_수_있고_범위를_검증하며_현황은_스터디원만_본다() throws Exception {
        String leader = bearerOf("goal-leader@studyon.dev", "목표장");
        Long studyId = createStudy(leader, "목표 스터디", 5);
        String stranger = bearerOf("goal-stranger@studyon.dev", "구경꾼");

        mockMvc.perform(put("/api/studies/" + studyId + "/weekly-goal").header("Authorization", stranger)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"minutes\":120}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/studies/" + studyId + "/weekly-goal").header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"minutes\":30}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_WEEKLY_GOAL"));
        mockMvc.perform(get("/api/studies/" + studyId + "/board").header("Authorization", stranger))
                .andExpect(status().isForbidden());

        // 목표가 없으면 달성률은 null
        mockMvc.perform(get("/api/studies/" + studyId + "/board").header("Authorization", leader))
                .andExpect(jsonPath("$.weeklyGoalMinutes").doesNotExist())
                .andExpect(jsonPath("$.members[0].goalPercent").doesNotExist());
    }

    private void record(String bearer, int seconds) throws Exception {
        Instant end = Instant.now().minus(1, ChronoUnit.MINUTES);
        mockMvc.perform(post("/api/study-logs").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startedAt":"%s","endedAt":"%s","focusSeconds":%d,"postureWarnings":0}
                                """.formatted(end.minusSeconds(seconds), end, seconds)))
                .andExpect(status().isCreated());
    }
}
