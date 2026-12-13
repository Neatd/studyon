package com.studyon.quiz;

import com.jayway.jsonpath.JsonPath;
import com.studyon.notebook.TextProcessingTest;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 문제집을 스터디에 공유하고 함께 풀기 */
class StudyQuizApiTest extends IntegrationTest {

    static final String NOTES = String.join(" ", TextProcessingTest.DB_NOTES);

    @Test
    void 공유한_문제집을_스터디원이_풀고_첫_도전_점수로_순위를_비교한다() throws Exception {
        String owner = bearerOf("sq-owner@studyon.dev", "출제자");
        String mate = bearerOf("sq-mate@studyon.dev", "스터디원");
        String outsider = bearerOf("sq-out@studyon.dev", "외부인");
        Long studyId = createStudy(owner, "정처기 스터디", 5);
        mockMvc.perform(post("/api/studies/" + studyId + "/members").header("Authorization", mate)).andExpect(status().isCreated());

        long quizId = createQuiz(owner);
        // 공유 전에는 스터디원도 못 연다
        mockMvc.perform(get("/api/quizzes/" + quizId).header("Authorization", mate)).andExpect(status().isNotFound());

        mockMvc.perform(get("/api/quizzes/" + quizId + "/shares").header("Authorization", owner))
                .andExpect(jsonPath("$[0].studyId").value(studyId))
                .andExpect(jsonPath("$[0].shared").value(false));
        mockMvc.perform(post("/api/studies/" + studyId + "/quizzes").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quizId\":%d,\"message\":\"이번 주 DB 범위예요\"}".formatted(quizId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sharedByNickname").value("출제자"))
                .andExpect(jsonPath("$.solvedMembers").value(0));
        mockMvc.perform(post("/api/studies/" + studyId + "/quizzes").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quizId\":%d}".formatted(quizId)))
                .andExpect(status().isConflict());

        // 스터디원에게 알림, 링크로 바로 풀러 간다
        mockMvc.perform(get("/api/notifications").header("Authorization", mate))
                .andExpect(jsonPath("$.content[0].type").value("QUIZ_SHARED"))
                .andExpect(jsonPath("$.content[0].link").value("/quizzes/" + quizId + "?study=" + studyId));

        // 스터디원은 풀 수 있고(내 문제집은 아님), 외부인은 여전히 못 연다
        String view = mockMvc.perform(get("/api/quizzes/" + quizId).header("Authorization", mate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mine").value(false))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(get("/api/quizzes/" + quizId).header("Authorization", outsider)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/studies/" + studyId + "/quizzes/" + quizId + "/leaderboard").header("Authorization", outsider))
                .andExpect(status().isForbidden());

        List<Number> questionIds = JsonPath.read(view, "$.questions[*].id");
        // 아직 안 풀었으면 문제별 정답률은 숨김
        mockMvc.perform(get("/api/studies/" + studyId + "/quizzes/" + quizId + "/leaderboard").header("Authorization", mate))
                .andExpect(jsonPath("$.solved").value(false))
                .andExpect(jsonPath("$.questions", hasSize(0)));

        submitWrong(mate, quizId, questionIds); // 스터디원: 0점 → 오답 카드는 노트북에 묶이지 않은 내 카드
        submitWrong(owner, quizId, questionIds);
        submitWrong(mate, quizId, questionIds); // 다시 풀어도 순위는 첫 도전 기준

        mockMvc.perform(get("/api/studies/" + studyId + "/quizzes/" + quizId + "/leaderboard").header("Authorization", mate))
                .andExpect(jsonPath("$.solved").value(true))
                .andExpect(jsonPath("$.ranking", hasSize(2)))
                .andExpect(jsonPath("$.ranking[0].nickname").value("스터디원")) // 같은 0점이면 먼저 푼 사람이 위
                .andExpect(jsonPath("$.ranking[0].attempts").value(2))
                .andExpect(jsonPath("$.ranking[0].me").value(true))
                .andExpect(jsonPath("$.ranking[1].rank").value(1))
                .andExpect(jsonPath("$.questions", hasSize(questionIds.size())))
                .andExpect(jsonPath("$.questions[0].correctPercent").value(0))
                .andExpect(jsonPath("$.questions[0].solvedCount").value(2));
        mockMvc.perform(get("/api/studies/" + studyId + "/quizzes").header("Authorization", mate))
                .andExpect(jsonPath("$[0].solvedMembers").value(2))
                .andExpect(jsonPath("$[0].myFirstPercent").value(0))
                .andExpect(jsonPath("$[0].canUnshare").value(false));
        mockMvc.perform(get("/api/flashcards/due").header("Authorization", mate))
                .andExpect(jsonPath("$[0].notebookId").value(nullValue()));

        // 공유한 사람이 아니면 해제 불가, 공유한 사람은 가능 → 스터디원은 다시 못 연다
        mockMvc.perform(delete("/api/studies/" + studyId + "/quizzes/" + quizId).header("Authorization", mate))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/studies/" + studyId + "/quizzes/" + quizId).header("Authorization", owner))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/quizzes/" + quizId).header("Authorization", mate)).andExpect(status().isNotFound());
    }

    @Test
    void 남의_문제집은_공유할_수_없고_공유된_문제집도_원래_주인이_지우면_함께_사라진다() throws Exception {
        String owner = bearerOf("sq-owner2@studyon.dev", "주인");
        String mate = bearerOf("sq-mate2@studyon.dev", "멤버");
        Long studyId = createStudy(owner, "공유 스터디", 5);
        mockMvc.perform(post("/api/studies/" + studyId + "/members").header("Authorization", mate)).andExpect(status().isCreated());
        long quizId = createQuiz(owner);

        mockMvc.perform(post("/api/studies/" + studyId + "/quizzes").header("Authorization", mate)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quizId\":%d}".formatted(quizId)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/studies/" + studyId + "/quizzes").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quizId\":%d}".formatted(quizId)))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/quizzes/" + quizId).header("Authorization", owner)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/studies/" + studyId + "/quizzes").header("Authorization", mate))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    private long createQuiz(String bearer) throws Exception {
        String nb = mockMvc.perform(post("/api/notebooks").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"DB\",\"emoji\":\"📗\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long notebookId = ((Number) JsonPath.read(nb, "$.id")).longValue();
        mockMvc.perform(post("/api/notebooks/" + notebookId + "/sources/text").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"DB\",\"text\":\"%s\"}".formatted(NOTES)))
                .andExpect(status().isCreated());
        String quiz = mockMvc.perform(post("/api/notebooks/" + notebookId + "/quizzes").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":3,\"difficulty\":\"NORMAL\",\"types\":[\"MULTIPLE_CHOICE\"]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(quiz, "$.id")).longValue();
    }

    private void submitWrong(String bearer, long quizId, List<Number> questionIds) throws Exception {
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
