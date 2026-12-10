package com.studyon.notification;

import com.jayway.jsonpath.JsonPath;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationApiTest extends IntegrationTest {

    @Test
    void 내_스터디에_누가_가입하면_스터디장에게_알림이_오고_모두_읽음으로_바꿀_수_있다() throws Exception {
        String leader = bearerOf("noti-leader@studyon.dev", "알림장");
        Long studyId = createStudy(leader, "알림 스터디", 5);
        String joiner = bearerOf("noti-joiner@studyon.dev", "새멤버");
        mockMvc.perform(post("/api/studies/" + studyId + "/members").header("Authorization", joiner))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", leader))
                .andExpect(jsonPath("$.count").value(1));
        mockMvc.perform(get("/api/notifications").header("Authorization", leader))
                .andExpect(jsonPath("$.content[0].type").value("STUDY_JOINED"))
                .andExpect(jsonPath("$.content[0].body").value("새멤버님이 가입했어요. 환영 인사를 남겨보세요!"))
                .andExpect(jsonPath("$.content[0].link").value("/studies/" + studyId))
                .andExpect(jsonPath("$.content[0].read").value(false));

        mockMvc.perform(post("/api/notifications/read-all").header("Authorization", leader))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", leader))
                .andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void 새_글은_작성자를_뺀_스터디원에게만_알리고_남의_알림은_읽을_수_없다() throws Exception {
        String leader = bearerOf("post-leader@studyon.dev", "글쓴이");
        Long studyId = createStudy(leader, "글 알림 스터디", 5);
        String member = bearerOf("post-member@studyon.dev", "읽는이");
        mockMvc.perform(post("/api/studies/" + studyId + "/members").header("Authorization", member))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/studies/" + studyId + "/posts").header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"오늘 범위 공유\",\"content\":\"3장까지\"}"))
                .andExpect(status().isCreated());

        String body = mockMvc.perform(get("/api/notifications").header("Authorization", member))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].type").value("NEW_POST"))
                .andExpect(jsonPath("$.content[0].title").value("[글 알림 스터디] 새 글: 오늘 범위 공유"))
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(body, "$.content[0].id");

        // 작성자(스터디장)는 가입 알림 1개만 있고 새 글 알림은 없다
        mockMvc.perform(get("/api/notifications").header("Authorization", leader))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].type").value("STUDY_JOINED"));

        mockMvc.perform(post("/api/notifications/" + id + "/read").header("Authorization", leader))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/notifications/" + id + "/read").header("Authorization", member))
                .andExpect(status().isNoContent());
    }

    @Test
    void 오늘_목표를_처음_넘긴_기록에서만_목표_달성_알림이_온다() throws Exception {
        String bearer = bearerOf("goal-noti@studyon.dev", "목표왕");
        mockMvc.perform(patch("/api/members/me/goal").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dailyGoalMinutes\":10}"))
                .andExpect(status().isOk());

        record(bearer, 300, 40);   // 5분: 아직 미달
        record(bearer, 360, 30);   // 누적 11분: 달성 → 알림
        record(bearer, 600, 20);   // 이미 달성한 날: 알림 없음

        mockMvc.perform(get("/api/notifications").header("Authorization", bearer))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].type").value("GOAL_ACHIEVED"))
                .andExpect(jsonPath("$.content[0].title").value("오늘 목표 10분 달성! 🎉"));
    }

    /** secondsAgo 초 전에 끝난 seconds 초짜리 세션 (모두 최근 몇 분 안이라 '오늘' 기록이 된다) */
    private void record(String bearer, int seconds, int secondsAgo) throws Exception {
        Instant end = Instant.now().minus(secondsAgo, ChronoUnit.SECONDS);
        Instant start = end.minusSeconds(seconds);
        mockMvc.perform(post("/api/study-logs").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startedAt":"%s","endedAt":"%s","focusSeconds":%d,"postureWarnings":0}
                                """.formatted(start, end, seconds)))
                .andExpect(status().isCreated());
    }
}
