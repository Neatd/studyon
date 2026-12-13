package com.studyon.planner;

import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Clock;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PlannerApiTest extends IntegrationTest {

    @Autowired
    Clock clock;

    @Test
    void 과목과_시험으로_7일_계획을_짜고_오늘_블록에는_실제_공부_시간이_붙는다() throws Exception {
        String bearer = bearerOf("planner@studyon.dev", "계획러");
        mockMvc.perform(get("/api/planner").header("Authorization", bearer)).andExpect(status().isNoContent());

        String subject = mockMvc.perform(post("/api/subjects").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"데이터베이스\",\"color\":\"#4f46e5\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long subjectId = ((Number) com.jayway.jsonpath.JsonPath.read(subject, "$.id")).longValue();
        mockMvc.perform(post("/api/subjects").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"영어\",\"color\":\"#f59e0b\"}"))
                .andExpect(status().isCreated());
        String examDate = java.time.LocalDate.now(clock).plusDays(5).toString();
        mockMvc.perform(post("/api/exams").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"DB 기말\",\"examDate\":\"%s\",\"subjectId\":%d}".formatted(examDate, subjectId)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/planner").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedBy").value("RULE")) // 테스트에는 AI 키가 없다
                .andExpect(jsonPath("$.days", hasSize(7)))
                .andExpect(jsonPath("$.days[0].today").value(true))
                .andExpect(jsonPath("$.days[0].blocks", not(hasSize(0))))
                .andExpect(jsonPath("$.days[0].blocks[0].subject").value("데이터베이스"))
                .andExpect(jsonPath("$.days[0].blocks[0].doneMinutes").value(0))
                .andExpect(jsonPath("$.days[5].blocks[0].kind").value("EXAM"))
                .andExpect(jsonPath("$.headline").value(org.hamcrest.Matchers.containsString("DB 기말 D-5")))
                .andExpect(jsonPath("$.stale").value(false));

        mockMvc.perform(get("/api/planner").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days", hasSize(7)));
        // 다시 짜도 회원당 하나 (덮어쓰기)
        mockMvc.perform(post("/api/planner").header("Authorization", bearer)).andExpect(status().isOk());
    }
}
