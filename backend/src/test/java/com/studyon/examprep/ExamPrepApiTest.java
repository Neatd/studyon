package com.studyon.examprep;

import com.jayway.jsonpath.JsonPath;
import com.studyon.notebook.TextProcessingTest;
import com.studyon.support.IntegrationTest;
import com.studyon.support.MiddayClockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ExamPrepApiTest extends IntegrationTest {

    private static final String NOTES = String.join(" ", TextProcessingTest.DB_NOTES);

    @Test
    void 노트북을_고르기_전에는_계획이_없고_남의_시험_노트북은_쓸_수_없다() throws Exception {
        String me = bearerOf("ep-me@studyon.dev", "수험생");
        long examId = createExam(me, 10);

        mockMvc.perform(get("/api/exams/" + examId + "/prep").header("Authorization", me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exam.dDay").value(10))
                .andExpect(jsonPath("$.exam.notebookId").value(nullValue()))
                .andExpect(jsonPath("$.plan").value(nullValue()));
        mockMvc.perform(post("/api/exams/" + examId + "/mocks").header("Authorization", me))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EXAM_NO_NOTEBOOK"));

        String other = bearerOf("ep-other@studyon.dev", "다른사람");
        long othersNotebook = createNotebook(other);
        mockMvc.perform(get("/api/exams/" + examId + "/prep").header("Authorization", other))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EXAM_NOT_FOUND"));
        mockMvc.perform(put("/api/exams/" + examId + "/notebook").header("Authorization", me)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"notebookId\":%d}".formatted(othersNotebook)))
                .andExpect(status().isNotFound());
    }

    @Test
    void 노트북을_고르면_시험날까지_계획이_나오고_모의고사를_보면_점수와_다음_회차가_남는다() throws Exception {
        String me = bearerOf("ep-plan@studyon.dev", "계획러");
        long examId = createExam(me, 10);
        long notebookId = createNotebook(me);

        mockMvc.perform(put("/api/exams/" + examId + "/notebook").header("Authorization", me)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"notebookId\":%d}".formatted(notebookId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exam.notebookId").value(notebookId))
                .andExpect(jsonPath("$.exam.notebookTitle").value("DB 시험 범위"))
                .andExpect(jsonPath("$.readiness").value(nullValue()))
                .andExpect(jsonPath("$.plan.headline", containsString("진단 모의고사")))
                .andExpect(jsonPath("$.plan.days", hasSize(11))) // 오늘(D-10) ~ 시험날(D-0)
                .andExpect(jsonPath("$.plan.days[0].tasks[0].kind").value("MOCK_EXAM"))
                .andExpect(jsonPath("$.plan.days[0].tasks[0].done").value(false))
                .andExpect(jsonPath("$.plan.days[9].tasks[0].kind").value("FINAL_REVIEW"))
                .andExpect(jsonPath("$.plan.days[10].tasks[0].kind").value("EXAM_DAY"));

        // 모의고사 1회: 아직 안 풀었으면 다시 눌러도 같은 문제집 (AI 사용량을 두 번 쓰지 않게)
        String first = mockMvc.perform(post("/api/exams/" + examId + "/mocks").header("Authorization", me))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.round").value(1))
                .andReturn().getResponse().getContentAsString();
        long quizId = ((Number) JsonPath.read(first, "$.quizId")).longValue();
        mockMvc.perform(post("/api/exams/" + examId + "/mocks").header("Authorization", me))
                .andExpect(jsonPath("$.quizId").value(quizId))
                .andExpect(jsonPath("$.round").value(1));
        String quiz = mockMvc.perform(get("/api/quizzes/" + quizId).header("Authorization", me))
                .andExpect(jsonPath("$.title").value("정보처리기사 모의고사 1회"))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(get("/api/exams/" + examId + "/prep").header("Authorization", me))
                .andExpect(jsonPath("$.mocks", hasSize(1)))
                .andExpect(jsonPath("$.mocks[0].percent").value(nullValue()))
                .andExpect(jsonPath("$.plan.days[0].tasks[0].kind").value("MOCK_EXAM"))
                .andExpect(jsonPath("$.plan.days[0].tasks[0].round").value(1))
                .andExpect(jsonPath("$.plan.days[0].tasks[0].done").value(false));

        // 풀면 첫 점수가 남아 오늘 할 일이 완료되고, 다시 누르면 2회가 만들어진다
        List<Number> questionIds = JsonPath.read(quiz, "$.questions[*].id");
        submitAllWrong(me, quizId, questionIds);
        mockMvc.perform(get("/api/exams/" + examId + "/prep").header("Authorization", me))
                .andExpect(jsonPath("$.mocks[0].percent").value(0))
                .andExpect(jsonPath("$.plan.days[0].tasks[0].done").value(true));
        mockMvc.perform(post("/api/exams/" + examId + "/mocks").header("Authorization", me))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.round").value(2));

        // 시험을 지우면 모의고사 회차 기록도 함께 지워진다 (FK ON DELETE CASCADE)
        mockMvc.perform(delete("/api/exams/" + examId).header("Authorization", me))
                .andExpect(status().isNoContent());
    }

    private long createExam(String bearer, int daysLater) throws Exception {
        LocalDate date = LocalDate.now(MiddayClockConfig.ZONE).plusDays(daysLater);
        String body = mockMvc.perform(post("/api/exams").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"정보처리기사\",\"examDate\":\"%s\"}".formatted(date)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long createNotebook(String bearer) throws Exception {
        String nb = mockMvc.perform(post("/api/notebooks").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"DB 시험 범위\",\"emoji\":\"📗\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long notebookId = ((Number) JsonPath.read(nb, "$.id")).longValue();
        mockMvc.perform(post("/api/notebooks/" + notebookId + "/sources/text").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"DB\",\"text\":\"%s\"}".formatted(NOTES)))
                .andExpect(status().isCreated());
        return notebookId;
    }

    private void submitAllWrong(String bearer, long quizId, List<Number> questionIds) throws Exception {
        StringBuilder answers = new StringBuilder("{\"answers\":{");
        for (int i = 0; i < questionIds.size(); i++) {
            answers.append(i == 0 ? "" : ",").append('"').append(questionIds.get(i)).append("\":\"모름\"");
        }
        answers.append("}}");
        mockMvc.perform(post("/api/quizzes/" + quizId + "/attempts").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(answers.toString()))
                .andExpect(status().isCreated());
    }
}
