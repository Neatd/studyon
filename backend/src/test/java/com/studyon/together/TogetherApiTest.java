package com.studyon.together;

import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TogetherApiTest extends IntegrationTest {

    private static final String PLAN = "{\"focusMinutes\":25,\"breakMinutes\":5,\"rounds\":4}";

    @Test
    void 스터디원만_볼_수_있고_시작하면_모두에게_같은_타이머가_보인다() throws Exception {
        String leader = bearerOf("tg-leader@studyon.dev", "방장");
        Long studyId = createStudy(leader, "함께 집중 스터디", 5);
        String outsider = bearerOf("tg-out@studyon.dev", "외부인");

        mockMvc.perform(get(url(studyId)).header("Authorization", outsider))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));
        mockMvc.perform(get(url(studyId) + "/stream").header("Authorization", outsider))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(url(studyId)).header("Authorization", leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session").value(nullValue()))
                .andExpect(jsonPath("$.participants", hasSize(0)));

        mockMvc.perform(post(url(studyId)).header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON).content(PLAN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.session.phase").value("FOCUS"))
                .andExpect(jsonPath("$.session.round").value(1))
                .andExpect(jsonPath("$.session.rounds").value(4))
                .andExpect(jsonPath("$.session.hostNickname").value("방장"));

        String body = mockMvc.perform(get(url(studyId)).header("Authorization", leader))
                .andReturn().getResponse().getContentAsString();
        long startedAt = ((Number) com.jayway.jsonpath.JsonPath.read(body, "$.session.startedAt")).longValue();
        long endsAt = ((Number) com.jayway.jsonpath.JsonPath.read(body, "$.session.endsAt")).longValue();
        assertThat(endsAt - startedAt).as("25×4 + 5×3 = 115분").isEqualTo(115 * 60_000L);

        // 진행 중이면 다시 시작할 수 없다
        mockMvc.perform(post(url(studyId)).header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON).content(PLAN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TOGETHER_ALREADY_RUNNING"));
    }

    @Test
    void 설정_범위를_벗어나면_400() throws Exception {
        String leader = bearerOf("tg-valid@studyon.dev", "검증");
        Long studyId = createStudy(leader, "검증 스터디", 5);
        mockMvc.perform(post(url(studyId)).header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"focusMinutes\":3,\"breakMinutes\":5,\"rounds\":4}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(url(studyId)).header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"focusMinutes\":25,\"breakMinutes\":5,\"rounds\":9}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 시작한_사람이나_스터디장만_멈출_수_있다() throws Exception {
        String leader = bearerOf("tg-stop-l@studyon.dev", "스터디장");
        Long studyId = createStudy(leader, "멈춤 스터디", 5);
        String host = join(studyId, "tg-stop-h@studyon.dev", "시작한사람");
        String other = join(studyId, "tg-stop-o@studyon.dev", "다른멤버");

        mockMvc.perform(post(url(studyId)).header("Authorization", host)
                        .contentType(MediaType.APPLICATION_JSON).content(PLAN))
                .andExpect(status().isCreated());
        mockMvc.perform(delete(url(studyId)).header("Authorization", other))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_TOGETHER_HOST"));
        mockMvc.perform(delete(url(studyId)).header("Authorization", leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session").value(nullValue()));
        mockMvc.perform(delete(url(studyId)).header("Authorization", host))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TOGETHER_NOT_RUNNING"));
        // 멈춘 뒤에는 다시 시작할 수 있다
        mockMvc.perform(post(url(studyId)).header("Authorization", other)
                        .contentType(MediaType.APPLICATION_JSON).content(PLAN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.session.hostNickname").value("다른멤버"));
    }

    @Test
    void 방에_들어오면_SSE_로_상태를_받고_자리_비움이_보이며_방에_없는_사람에게만_알림이_간다() throws Exception {
        String leader = bearerOf("tg-sse-l@studyon.dev", "방장님");
        Long studyId = createStudy(leader, "실시간 스터디", 5);
        String here = join(studyId, "tg-sse-h@studyon.dev", "들어온사람");
        String absent = join(studyId, "tg-sse-a@studyon.dev", "없는사람");

        MvcResult stream = mockMvc.perform(get(url(studyId) + "/stream").header("Authorization", here))
                .andExpect(request().asyncStarted())
                .andReturn();
        assertThat(awaitContent(stream, "들어온사람")).as("들어오자마자 받는 상태").contains("event:state");
        assertThat(stream.getResponse().getHeader("X-Accel-Buffering")).isEqualTo("no");

        mockMvc.perform(get(url(studyId)).header("Authorization", leader))
                .andExpect(jsonPath("$.participants", hasSize(1)))
                .andExpect(jsonPath("$.participants[0].nickname").value("들어온사람"))
                .andExpect(jsonPath("$.participants[0].away").value(false));

        mockMvc.perform(put(url(studyId) + "/away").header("Authorization", here)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"away\":true}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(url(studyId)).header("Authorization", leader))
                .andExpect(jsonPath("$.participants[0].away").value(true));
        // 방에 없는 사람의 자리 비움은 아무것도 바꾸지 않는다
        mockMvc.perform(put(url(studyId) + "/away").header("Authorization", absent)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"away\":true}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(url(studyId)).header("Authorization", leader))
                .andExpect(jsonPath("$.participants", hasSize(1)));

        // 시작하면 방 안의 사람은 스트림으로 바로 알고, 방에 없는 사람에게만 알림
        mockMvc.perform(post(url(studyId)).header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON).content(PLAN))
                .andExpect(status().isCreated());
        assertThat(awaitContent(stream, "\"phase\":\"FOCUS\"")).contains("\"hostNickname\":\"방장님\"");

        mockMvc.perform(get("/api/notifications").header("Authorization", absent))
                .andExpect(jsonPath("$.content[0].type").value("TOGETHER"))
                .andExpect(jsonPath("$.content[0].link").value("/studies/" + studyId + "/together"));
        String hereNotifications = mockMvc.perform(get("/api/notifications").header("Authorization", here))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(hereNotifications).doesNotContain("\"TOGETHER\"");
    }

    private static String url(Long studyId) {
        return "/api/studies/" + studyId + "/together";
    }

    private String join(Long studyId, String email, String nickname) throws Exception {
        String bearer = bearerOf(email, nickname);
        mockMvc.perform(post("/api/studies/" + studyId + "/members").header("Authorization", bearer))
                .andExpect(status().isCreated());
        return bearer;
    }

    /** 스트림에 text 가 올 때까지 기다렸다가 받은 내용을 돌려준다 (최대 3초) */
    private static String awaitContent(MvcResult result, String text) throws Exception {
        long until = System.currentTimeMillis() + 3_000;
        String body = "";
        while (System.currentTimeMillis() < until) {
            body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
            if (body.contains(text)) {
                return body;
            }
            Thread.sleep(50);
        }
        return body;
    }
}
