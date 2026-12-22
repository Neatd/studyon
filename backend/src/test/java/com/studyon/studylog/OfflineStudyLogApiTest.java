package com.studyon.studylog;

import com.jayway.jsonpath.JsonPath;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OfflineStudyLogApiTest extends IntegrationTest {

    private static final String CLIENT_ID = "3f2b8c1e-7d4a-4b9e-a1c2-5e6f7a8b9c0d";

    private String body(Instant start, Instant end, int seconds, String clientId) {
        return """
                {"startedAt":"%s","endedAt":"%s","focusSeconds":%d,"postureWarnings":1%s}
                """.formatted(start, end, seconds, clientId == null ? "" : ",\"clientId\":\"" + clientId + "\"");
    }

    @Test
    void 오프라인에서_모았다_다시_보낸_기록은_같은_번호면_한_번만_저장한다() throws Exception {
        String bearer = bearerOf("offline@studyon.dev", "오프라인");
        // 어제 지하철에서 한 집중 (연결이 끊긴 채로 저장해 뒀다가 오늘 올림)
        Instant end = Instant.now().minus(1, ChronoUnit.DAYS);
        Instant start = end.minus(25, ChronoUnit.MINUTES);

        String first = mockMvc.perform(post("/api/study-logs").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body(start, end, 1500, CLIENT_ID)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        // 응답을 못 받고 끊겨서 한 번 더 보냄
        String again = mockMvc.perform(post("/api/study-logs").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body(start, end, 1500, CLIENT_ID)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat((Integer) JsonPath.read(again, "$.id")).isEqualTo(JsonPath.read(first, "$.id"));

        mockMvc.perform(get("/api/study-logs/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.totalElements").value(1));

        // 번호가 없거나 다르면 새 기록 (예전 클라이언트와 호환)
        mockMvc.perform(post("/api/study-logs").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body(start, end, 1500, null)))
                .andExpect(status().isCreated());
        // 다른 회원이 같은 번호를 써도 그 사람 기록으로 따로 저장된다 (번호는 회원 안에서만 유일)
        String other = bearerOf("offline2@studyon.dev", "다른사람");
        mockMvc.perform(post("/api/study-logs").header("Authorization", other)
                        .contentType(MediaType.APPLICATION_JSON).content(body(start, end, 1500, CLIENT_ID)))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/study-logs/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.totalElements").value(2));

        // 이상한 번호는 거절
        mockMvc.perform(post("/api/study-logs").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body(start, end, 1500, "../../x")))
                .andExpect(status().isBadRequest());
    }
}
