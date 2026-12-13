package com.studyon.notebook;

import com.jayway.jsonpath.JsonPath;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 답변 스트리밍(SSE).
 * 답변은 별도 스레드에서 만들어지므로, 테스트 데이터가 롤백되는 테스트 트랜잭션 안에 있으면 그 스레드가 보지 못한다.
 * 그래서 이 클래스만 트랜잭션 없이 실제로 저장한다 (이메일을 겹치지 않게 써서 다른 테스트에 영향 없음).
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class NotebookStreamApiTest extends IntegrationTest {

    @Test
    void 스트리밍으로_질문하면_SSE_로_최종_답변을_받고_기록에도_남는다() throws Exception {
        String bearer = bearerOf("nb-stream@studyon.dev", "스트림");
        long notebookId = createNotebook(bearer);
        mockMvc.perform(post("/api/notebooks/" + notebookId + "/sources/text").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"DB 요약 노트\",\"text\":\"%s\"}".formatted(NotebookApiTest.NOTES)))
                .andExpect(status().isCreated());

        MvcResult result = mockMvc.perform(post("/api/notebooks/" + notebookId + "/messages/stream").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"인덱스는 왜 쓰나요?\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        String events = awaitStreamEnd(result);

        // 키가 없는 테스트 환경: AI 조각(delta) 없이 오프라인 답변이 done 으로 온다
        assertThat(events).as("SSE 응답 전체").contains("event:done").contains("OFFLINE").contains("인덱스");
        assertThat(result.getResponse().getHeader("X-Accel-Buffering")).isEqualTo("no");
        mockMvc.perform(get("/api/notebooks/" + notebookId + "/messages").header("Authorization", bearer))
                .andExpect(jsonPath("$", hasSize(2)));

        // 남의 노트북이면 스트림을 열기 전에 404
        String other = bearerOf("nb-stream2@studyon.dev", "다른사람");
        mockMvc.perform(post("/api/notebooks/" + notebookId + "/messages/stream").header("Authorization", other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"인덱스\"}"))
                .andExpect(status().isNotFound());
    }

    /** 스트림이 done/error 로 끝날 때까지 기다렸다가 받은 내용을 돌려준다 (최대 10초) */
    private static String awaitStreamEnd(MvcResult result) throws Exception {
        long until = System.currentTimeMillis() + 10_000;
        String body = "";
        while (System.currentTimeMillis() < until) {
            body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
            if (body.contains("event:done") || body.contains("event:error")) {
                return body;
            }
            Thread.sleep(50);
        }
        return body;
    }

    private long createNotebook(String bearer) throws Exception {
        String body = mockMvc.perform(post("/api/notebooks").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"스트리밍\",\"emoji\":\"📗\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
