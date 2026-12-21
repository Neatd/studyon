package com.studyon.game;

import com.jayway.jsonpath.JsonPath;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 레벨·배지·주간 리그·스터디 챌린지 */
class GameApiTest extends IntegrationTest {

    @Test
    void 집중하면_XP와_첫_배지를_받고_배지는_한_번만_알린다() throws Exception {
        String bearer = bearerOf("game-me@studyon.dev", "게이머");
        mockMvc.perform(get("/api/game/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.level.level").value(1))
                .andExpect(jsonPath("$.level.totalXp").value(0))
                .andExpect(jsonPath("$.week.globalRank").value(nullValue()))
                .andExpect(jsonPath("$.badges", hasSize(12)))
                .andExpect(jsonPath("$.newlyEarned", hasSize(0)));

        record(bearer, 30 * 60);
        mockMvc.perform(get("/api/game/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.level.totalXp").value(30))
                .andExpect(jsonPath("$.week.xp").value(30))
                .andExpect(jsonPath("$.week.focusMinutes").value(30))
                .andExpect(jsonPath("$.week.studyDays").value(1))
                .andExpect(jsonPath("$.week.globalRank").value(1))
                .andExpect(jsonPath("$.newlyEarned[0]").value("FIRST_FOCUS"))
                .andExpect(jsonPath("$.badges[?(@.code=='FIRST_FOCUS')].earned").value(hasItem(true)));
        // 두 번째 조회에서는 새 배지가 아니다
        mockMvc.perform(get("/api/game/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.newlyEarned", hasSize(0)))
                .andExpect(jsonPath("$.badges[?(@.code=='FIRST_FOCUS')].earnedAt").value(hasItem(org.hamcrest.Matchers.notNullValue())));
        mockMvc.perform(get("/api/notifications").header("Authorization", bearer))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].type").value("BADGE"))
                .andExpect(jsonPath("$.content[0].link").value("/game"));
    }

    @Test
    void 스터디_리그는_멤버끼리_이번_주_XP로_순위를_매기고_안_한_멤버도_보인다() throws Exception {
        String leader = bearerOf("game-lead@studyon.dev", "스터디장");
        String mate = bearerOf("game-mate@studyon.dev", "스터디원");
        String outsider = bearerOf("game-out@studyon.dev", "외부인");
        Long studyId = createStudy(leader, "리그 스터디", 5);
        mockMvc.perform(post("/api/studies/" + studyId + "/members").header("Authorization", mate)).andExpect(status().isCreated());
        record(mate, 20 * 60);
        record(outsider, 50 * 60);

        mockMvc.perform(get("/api/game/league").param("studyId", studyId.toString()).header("Authorization", leader))
                .andExpect(jsonPath("$.scope").value("STUDY"))
                .andExpect(jsonPath("$.players").value(2))
                .andExpect(jsonPath("$.top[0].nickname").value("스터디원"))
                .andExpect(jsonPath("$.top[0].xp").value(20))
                .andExpect(jsonPath("$.top[1].rank").value(2))
                .andExpect(jsonPath("$.me.nickname").value("스터디장"))
                .andExpect(jsonPath("$.me.xp").value(0));
        mockMvc.perform(get("/api/game/league").param("studyId", studyId.toString()).header("Authorization", outsider))
                .andExpect(status().isForbidden());

        // 전체 리그: 이번 주 활동한 사람만, 외부인이 1등
        mockMvc.perform(get("/api/game/league").header("Authorization", outsider))
                .andExpect(jsonPath("$.scope").value("GLOBAL"))
                .andExpect(jsonPath("$.me.rank").value(1))
                .andExpect(jsonPath("$.me.xp").value(50));
    }

    @Test
    void 챌린지를_열면_스터디원에게_알리고_각자_진행도를_보여준다() throws Exception {
        String leader = bearerOf("ch-lead@studyon.dev", "스터디장");
        String mate = bearerOf("ch-mate@studyon.dev", "스터디원");
        String outsider = bearerOf("ch-out@studyon.dev", "외부인");
        Long studyId = createStudy(leader, "챌린지 스터디", 5);
        mockMvc.perform(post("/api/studies/" + studyId + "/members").header("Authorization", mate)).andExpect(status().isCreated());

        String created = mockMvc.perform(post("/api/studies/" + studyId + "/challenges").header("Authorization", mate)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"이번 주 5시간\",\"metric\":\"FOCUS_MINUTES\",\"target\":60,\"days\":7}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.daysLeft").value(7))
                .andExpect(jsonPath("$.participants").value(2))
                .andExpect(jsonPath("$.canDelete").value(true))
                .andReturn().getResponse().getContentAsString();
        long challengeId = ((Number) JsonPath.read(created, "$.id")).longValue();
        mockMvc.perform(get("/api/notifications").header("Authorization", leader))
                .andExpect(jsonPath("$.content[0].type").value("CHALLENGE"))
                .andExpect(jsonPath("$.content[0].link").value("/studies/" + studyId + "?tab=challenges"));

        record(leader, 90 * 60);
        record(mate, 30 * 60);
        mockMvc.perform(get("/api/studies/" + studyId + "/challenges").header("Authorization", leader))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].completed").value(1))
                .andExpect(jsonPath("$[0].members[0].nickname").value("스터디장"))
                .andExpect(jsonPath("$[0].members[0].percent").value(100))
                .andExpect(jsonPath("$[0].members[1].value").value(30))
                .andExpect(jsonPath("$[0].members[1].percent").value(50))
                .andExpect(jsonPath("$[0].mine.done").value(true))
                .andExpect(jsonPath("$[0].canDelete").value(true)); // 스터디장
        mockMvc.perform(get("/api/studies/" + studyId + "/challenges").header("Authorization", outsider))
                .andExpect(status().isForbidden());

        // 진행 중은 3개까지, 잘못된 기간은 400
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/studies/" + studyId + "/challenges").header("Authorization", leader)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"카드 %d\",\"metric\":\"CARDS\",\"target\":10,\"days\":3}".formatted(i)))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/studies/" + studyId + "/challenges").header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"넷째\",\"metric\":\"XP\",\"target\":10,\"days\":3}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/studies/" + studyId + "/challenges").header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"길다\",\"metric\":\"XP\",\"target\":10,\"days\":31}"))
                .andExpect(status().isBadRequest());

        // 삭제: 외부인 403, 만든 사람 가능
        mockMvc.perform(delete("/api/studies/" + studyId + "/challenges/" + challengeId).header("Authorization", outsider))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/studies/" + studyId + "/challenges/" + challengeId).header("Authorization", mate))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/studies/" + studyId + "/challenges").header("Authorization", mate))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].canDelete").value(false));

        // 스터디를 지우면 챌린지도 함께
        mockMvc.perform(delete("/api/studies/" + studyId).header("Authorization", leader)).andExpect(status().isNoContent());
    }

    /** 방금 끝난 seconds 초짜리 세션 */
    private void record(String bearer, int seconds) throws Exception {
        Instant end = Instant.now().minus(1, ChronoUnit.SECONDS);
        Instant start = end.minusSeconds(seconds);
        mockMvc.perform(post("/api/study-logs").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startedAt":"%s","endedAt":"%s","focusSeconds":%d,"postureWarnings":0}
                                """.formatted(start, end, seconds)))
                .andExpect(status().isCreated());
    }
}
