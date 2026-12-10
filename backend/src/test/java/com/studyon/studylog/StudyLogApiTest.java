package com.studyon.studylog;

import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
    @DisplayName("자세 점수와 자세 문제별 횟수를 저장하고, 요약에서 집중 시간 가중평균과 많은 순으로 돌려준다")
    void postureDetails() throws Exception {
        String bearer = bearerOf("posture@test.com", "자세왕");
        Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);

        // 20분 세션 점수 90, 10분 세션 점수 60 → 가중평균 (90*1200 + 60*600) / 1800 = 80
        saveLog(bearer, end.minus(25, ChronoUnit.MINUTES), end.minus(5, ChronoUnit.MINUTES), 1200, 3, 90,
                "{\"HEAD_DOWN\":2,\"SHOULDER_TILT\":1}");
        saveLog(bearer, end.minus(12, ChronoUnit.MINUTES), end.minus(2, ChronoUnit.MINUTES), 600, 2, 60,
                "{\"HEAD_DOWN\":2}");

        mockMvc.perform(get("/api/study-logs/me/summary").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weekPostureScore").value(80))
                .andExpect(jsonPath("$.weekIssues[0].code").value("HEAD_DOWN"))
                .andExpect(jsonPath("$.weekIssues[0].count").value(4))
                .andExpect(jsonPath("$.weekIssues[0].label").value("거북목·고개 숙임"));

        mockMvc.perform(get("/api/study-logs/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.content[0].postureScore").exists());
    }

    @Test
    @DisplayName("목표 시간을 정하고 그만큼 공부하면 달성률 100%, 연속 학습일 1, 잔디 12주(84칸)")
    void goalAndStreak() throws Exception {
        String bearer = bearerOf("goal@test.com", "목표왕");
        mockMvc.perform(patch("/api/members/me/goal")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dailyGoalMinutes\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyGoalMinutes").value(30));

        Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        saveLog(bearer, end.minus(31, ChronoUnit.MINUTES), end, 1800, 0, 100, "{}");

        mockMvc.perform(get("/api/study-logs/me/goal-status").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.todayGoalPercent").value(100))
                .andExpect(jsonPath("$.currentStreak").value(1))
                .andExpect(jsonPath("$.heatmap.length()").value(84))
                .andExpect(jsonPath("$.heatmap[83].level").value(4));
    }

    @Test
    @DisplayName("목표 시간은 10분 ~ 12시간만 허용")
    void rejectInvalidGoal() throws Exception {
        String bearer = bearerOf("badgoal@test.com", "목표");
        mockMvc.perform(patch("/api/members/me/goal")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dailyGoalMinutes\":5}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("자세 점수가 0~100 범위를 벗어나면 400")
    void rejectInvalidPostureScore() throws Exception {
        String bearer = bearerOf("score@test.com", "점수");
        Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        mockMvc.perform(post("/api/study-logs")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startedAt":"%s","endedAt":"%s","focusSeconds":60,"postureWarnings":0,"postureScore":150}
                                """.formatted(end.minus(5, ChronoUnit.MINUTES), end)))
                .andExpect(status().isBadRequest());
    }

    private void saveLog(String bearer, Instant start, Instant end, int focus, int warnings, int score, String issues)
            throws Exception {
        mockMvc.perform(post("/api/study-logs")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startedAt":"%s","endedAt":"%s","focusSeconds":%d,"postureWarnings":%d,"postureScore":%d,"postureIssues":%s}
                                """.formatted(start, end, focus, warnings, score, issues)))
                .andExpect(status().isCreated());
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
