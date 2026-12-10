package com.studyon.subject;

import com.jayway.jsonpath.JsonPath;
import com.studyon.support.IntegrationTest;
import com.studyon.support.MiddayClockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SubjectApiTest extends IntegrationTest {

    @Test
    void 과목별로_기록하면_과목별_공부_시간이_집계되고_과목을_지우면_과목_없음으로_남는다() throws Exception {
        String bearer = bearerOf("subject@studyon.dev", "과목");
        long algo = createSubject(bearer, "알고리즘", "#6366f1");
        long toeic = createSubject(bearer, "토익", "#f59e0b");

        record(bearer, algo, 3600);
        record(bearer, algo, 1800);
        record(bearer, toeic, 1800);
        record(bearer, null, 600);

        mockMvc.perform(get("/api/subjects/stats?days=7").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSeconds").value(7800))
                .andExpect(jsonPath("$.subjects", hasSize(3)))
                .andExpect(jsonPath("$.subjects[0].name").value("알고리즘"))
                .andExpect(jsonPath("$.subjects[0].focusSeconds").value(5400))
                .andExpect(jsonPath("$.subjects[0].sessions").value(2))
                .andExpect(jsonPath("$.subjects[0].percent").value(69));

        mockMvc.perform(delete("/api/subjects/" + toeic).header("Authorization", bearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/subjects/stats?days=7").header("Authorization", bearer))
                .andExpect(jsonPath("$.totalSeconds").value(7800))
                .andExpect(jsonPath("$.subjects", hasSize(2)))
                .andExpect(jsonPath("$.subjects[1].name").value("과목 없음"))
                .andExpect(jsonPath("$.subjects[1].focusSeconds").value(2400));
    }

    @Test
    void 같은_이름의_과목은_만들_수_없고_남의_과목으로는_기록할_수_없다() throws Exception {
        String owner = bearerOf("owner@studyon.dev", "주인");
        String other = bearerOf("other@studyon.dev", "남남");
        long subject = createSubject(owner, "수학", "#10b981");

        mockMvc.perform(post("/api/subjects").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\" 수학 \",\"color\":\"#10b981\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SUBJECT"));

        mockMvc.perform(post("/api/study-logs").header("Authorization", other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(logJson(subject, 600)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SUBJECT_NOT_FOUND"));

        mockMvc.perform(delete("/api/subjects/" + subject).header("Authorization", other))
                .andExpect(status().isNotFound());
    }

    @Test
    void 시험_일정은_D_day_순으로_보이고_지난_날짜는_등록할_수_없다() throws Exception {
        String bearer = bearerOf("exam@studyon.dev", "시험");
        LocalDate today = LocalDate.now(MiddayClockConfig.ZONE);

        createExam(bearer, "정보처리기사 필기", today.plusDays(30)).andExpect(status().isCreated());
        createExam(bearer, "토익", today.plusDays(3))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dDay").value(3));
        createExam(bearer, "어제 시험", today.minusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EXAM_IN_PAST"));

        mockMvc.perform(get("/api/exams").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].title").value("토익"))
                .andExpect(jsonPath("$[1].dDay").value(30));
    }

    @Test
    void 과목_색상_형식을_검증한다() throws Exception {
        String bearer = bearerOf("color@studyon.dev", "색상");
        mockMvc.perform(post("/api/subjects").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"영어\",\"color\":\"red\"}"))
                .andExpect(status().isBadRequest());
    }

    private long createSubject(String bearer, String name, String color) throws Exception {
        String body = mockMvc.perform(post("/api/subjects").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"color\":\"%s\"}".formatted(name, color)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private void record(String bearer, Long subjectId, int seconds) throws Exception {
        var result = mockMvc.perform(post("/api/study-logs").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(logJson(subjectId, seconds)))
                .andExpect(status().isCreated());
        if (subjectId != null) {
            result.andExpect(jsonPath("$.subjectId").value(subjectId));
        }
    }

    private static String logJson(Long subjectId, int seconds) {
        Instant end = Instant.now().minus(1, ChronoUnit.MINUTES);
        Instant start = end.minusSeconds(seconds);
        return """
                {"startedAt":"%s","endedAt":"%s","focusSeconds":%d,"postureWarnings":0,"subjectId":%s}
                """.formatted(start, end, seconds, subjectId);
    }

    private org.springframework.test.web.servlet.ResultActions createExam(String bearer, String title, LocalDate date) throws Exception {
        return mockMvc.perform(post("/api/exams").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"%s\",\"examDate\":\"%s\"}".formatted(title, date)));
    }
}
