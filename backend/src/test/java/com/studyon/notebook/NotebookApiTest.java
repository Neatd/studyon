package com.studyon.notebook;

import com.jayway.jsonpath.JsonPath;
import com.studyon.support.IntegrationTest;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AI 노트북 통합 테스트. 테스트에는 Gemini 키가 없으므로 모든 생성은 오프라인(규칙 기반) 경로로 동작한다
 * → AI 가 없어도 서비스가 끝까지 동작하는지를 검증한다. AI 출력 검증은 QuizParserTest 에서.
 */
class NotebookApiTest extends IntegrationTest {

    static final String NOTES = String.join(" ", TextProcessingTest.DB_NOTES);

    @Test
    void 텍스트_자료에_질문하면_관련_구절을_출처와_함께_답한다() throws Exception {
        String bearer = bearerOf("nb-chat@studyon.dev", "노트북");
        long notebookId = createNotebook(bearer, "데이터베이스 필기");
        addText(bearer, notebookId, "DB 요약 노트", NOTES).andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("TEXT"))
                .andExpect(jsonPath("$.charCount").value(greaterThan(300)));

        mockMvc.perform(get("/api/notebooks/" + notebookId).header("Authorization", bearer))
                .andExpect(jsonPath("$.sources", hasSize(1)))
                .andExpect(jsonPath("$.ai.available").value(false));

        String body = mockMvc.perform(post("/api/notebooks/" + notebookId + "/messages").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"인덱스는 왜 쓰나요?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("AI"))
                .andExpect(jsonPath("$.generatedBy").value("OFFLINE"))
                .andExpect(jsonPath("$.content").value(containsString("인덱스")))
                .andExpect(jsonPath("$.citations[0].sourceTitle").value("DB 요약 노트"))
                .andReturn().getResponse().getContentAsString();
        Number chunkId = JsonPath.read(body, "$.citations[0].chunkId");

        mockMvc.perform(get("/api/notebooks/" + notebookId + "/messages").header("Authorization", bearer))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].role").value("USER"))
                .andExpect(jsonPath("$[1].citations[0].chunkId").value(chunkId.intValue()));
        mockMvc.perform(get("/api/notebooks/" + notebookId + "/chunks/" + chunkId).header("Authorization", bearer))
                .andExpect(jsonPath("$.content").value(containsString("인덱스")));
    }

    @Test
    void 튜터_모드는_답_대신_빈칸으로_먼저_떠올리게_하고_다음_말로_채점한다() throws Exception {
        String bearer = bearerOf("nb-tutor@studyon.dev", "튜터");
        long notebookId = createNotebook(bearer, "튜터");
        addText(bearer, notebookId, "DB 요약 노트", NOTES).andExpect(status().isCreated());

        mockMvc.perform(post("/api/notebooks/" + notebookId + "/messages").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"교착상태는 언제 생겨요?\",\"tutor\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("TUTOR"))
                .andExpect(jsonPath("$.content").value(containsString("_____")))
                .andExpect(jsonPath("$.tutorAnswer").doesNotExist()); // 정답은 보내지 않는다

        mockMvc.perform(post("/api/notebooks/" + notebookId + "/messages").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"모르겠어요 정답 알려줘\",\"tutor\":true}"))
                .andExpect(jsonPath("$.mode").value("TUTOR"))
                .andExpect(jsonPath("$.content").value(containsString("정답은")));

        // 일반 질문은 예전처럼 바로 답한다
        mockMvc.perform(post("/api/notebooks/" + notebookId + "/messages").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"인덱스는 왜 쓰나요?\"}"))
                .andExpect(jsonPath("$.mode").doesNotExist());
        mockMvc.perform(get("/api/notebooks/" + notebookId + "/messages").header("Authorization", bearer))
                .andExpect(jsonPath("$[1].mode").value("TUTOR"));
    }

    @Test
    void PDF_는_텍스트를_쪽별로_추출하고_PDF_가_아닌_파일은_거절한다() throws Exception {
        String bearer = bearerOf("nb-pdf@studyon.dev", "피디에프");
        long notebookId = createNotebook(bearer, "OS 강의");

        MockMultipartFile pdf = new MockMultipartFile("file", "os-lecture.pdf", "application/pdf", samplePdf());
        mockMvc.perform(multipart("/api/notebooks/" + notebookId + "/sources/pdf").file(pdf).header("Authorization", bearer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("os-lecture"))
                .andExpect(jsonPath("$.pageCount").value(2))
                .andExpect(jsonPath("$.extraction").value("TEXT"));

        MockMultipartFile fake = new MockMultipartFile("file", "virus.pdf", "application/pdf", "MZ not a pdf".getBytes());
        mockMvc.perform(multipart("/api/notebooks/" + notebookId + "/sources/pdf").file(fake).header("Authorization", bearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_FILE"));
    }

    @Test
    void 자료로_학습_가이드와_문제집을_만들고_틀린_문제는_오답노트_카드가_된다() throws Exception {
        String bearer = bearerOf("nb-quiz@studyon.dev", "문제집");
        long notebookId = createNotebook(bearer, "정보처리기사");
        addText(bearer, notebookId, "DB", NOTES).andExpect(status().isCreated());

        mockMvc.perform(post("/api/notebooks/" + notebookId + "/guide").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedBy").value("OFFLINE"))
                .andExpect(jsonPath("$.keyPoints", not(hasSize(0))))
                .andExpect(jsonPath("$.terms[0].term", notNullValue()))
                // 마인드맵: 가운데는 노트북 제목, 큰 갈래는 핵심어
                .andExpect(jsonPath("$.mindMap.topic").value(notNullValue()))
                .andExpect(jsonPath("$.mindMap.children", not(hasSize(0))));
        mockMvc.perform(get("/api/notebooks/" + notebookId + "/guide").header("Authorization", bearer))
                .andExpect(jsonPath("$.mindMap.children[0].topic", notNullValue()));

        String quiz = mockMvc.perform(post("/api/notebooks/" + notebookId + "/quizzes").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":3,\"difficulty\":\"NORMAL\",\"types\":[\"MULTIPLE_CHOICE\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.questions", hasSize(3)))
                .andExpect(jsonPath("$.questions[0].choices", hasSize(4)))
                .andExpect(jsonPath("$.questions[0].answer").doesNotExist()) // 풀이 화면에는 정답이 없다
                .andReturn().getResponse().getContentAsString();
        Number quizId = JsonPath.read(quiz, "$.id");
        List<Number> questionIds = JsonPath.read(quiz, "$.questions[*].id");

        // 모두 틀리게 제출
        StringBuilder answers = new StringBuilder("{\"answers\":{");
        for (int i = 0; i < questionIds.size(); i++) {
            answers.append(i == 0 ? "" : ",").append('"').append(questionIds.get(i)).append("\":\"모름\"");
        }
        answers.append("}}");
        String attempt = mockMvc.perform(post("/api/quizzes/" + quizId + "/attempts").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(answers.toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.score").value(0))
                .andExpect(jsonPath("$.newFlashcards").value(3))
                .andExpect(jsonPath("$.results[0].correctAnswer", notNullValue()))
                .andExpect(jsonPath("$.results[0].source.sourceTitle").value("DB"))
                .andReturn().getResponse().getContentAsString();
        Number attemptId = JsonPath.read(attempt, "$.attemptId");

        // 왜 틀렸을까?: 헷갈린 지점·근거·요령·같은 자료의 새 연습 문제 (AI 없이도), 두 번째는 저장된 결과
        String feedbackUrl = "/api/quizzes/" + quizId + "/attempts/" + attemptId + "/questions/" + questionIds.getFirst() + "/feedback";
        String first = mockMvc.perform(post(feedbackUrl).header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedBy").value("OFFLINE"))
                .andExpect(jsonPath("$.diagnosis").value(containsString("정답은")))
                .andExpect(jsonPath("$.tip", notNullValue()))
                .andExpect(jsonPath("$.practice.choices", hasSize(4)))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(post(feedbackUrl).header("Authorization", bearer))
                .andExpect(content().json(first));
        // 남의 풀이는 볼 수 없다
        mockMvc.perform(post(feedbackUrl).header("Authorization", bearerOf("nb-other-fb@studyon.dev", "남의풀이")))
                .andExpect(status().isNotFound());

        // 개념별 숙련도: 다 틀렸으니 모두 약점, 약점 3개가 약점 집중 문제집 주제
        mockMvc.perform(get("/api/notebooks/" + notebookId + "/mastery").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.concepts", hasSize(3)))
                .andExpect(jsonPath("$.concepts[0].level").value("WEAK"))
                .andExpect(jsonPath("$.weak").value(3))
                .andExpect(jsonPath("$.weakest", hasSize(3)));

        mockMvc.perform(get("/api/notebooks/" + notebookId + "/quizzes").header("Authorization", bearer))
                .andExpect(jsonPath("$[0].lastScore").value(0))
                .andExpect(jsonPath("$[0].attempts").value(1));

        // 오답 카드는 바로 복습 대상
        String due = mockMvc.perform(get("/api/flashcards/due").header("Authorization", bearer))
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].origin", everyItem(org.hamcrest.Matchers.is("WRONG"))))
                .andExpect(jsonPath("$[0].back").value(containsString("정답:")))
                .andReturn().getResponse().getContentAsString();
        Number cardId = JsonPath.read(due, "$[0].id");

        mockMvc.perform(post("/api/flashcards/" + cardId + "/review").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":\"GOOD\"}"))
                .andExpect(jsonPath("$.intervalDays").value(1));
        mockMvc.perform(get("/api/flashcards/stats").header("Authorization", bearer))
                .andExpect(jsonPath("$.dueNow").value(2))
                .andExpect(jsonPath("$.reviewedToday").value(1))
                .andExpect(jsonPath("$.accuracyToday").value(100));

        // 같은 문제집을 다시 틀려도 카드가 중복으로 생기지 않는다
        mockMvc.perform(post("/api/quizzes/" + quizId + "/attempts").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(answers.toString()))
                .andExpect(jsonPath("$.newFlashcards").value(0));
    }

    @Test
    void 노트북은_만든_사람만_볼_수_있고_지우면_문제집과_카드도_함께_지워진다() throws Exception {
        String owner = bearerOf("nb-owner@studyon.dev", "주인장");
        long notebookId = createNotebook(owner, "비밀 노트");
        addText(owner, notebookId, "노트", NOTES).andExpect(status().isCreated());
        Number quizId = JsonPath.read(mockMvc.perform(post("/api/notebooks/" + notebookId + "/quizzes").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":3,\"difficulty\":\"EASY\",\"types\":[\"MULTIPLE_CHOICE\"]}"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/notebooks/" + notebookId + "/flashcards").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"count\":5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].origin").value("OFFLINE"));

        String other = bearerOf("nb-other@studyon.dev", "남의집");
        mockMvc.perform(get("/api/notebooks/" + notebookId).header("Authorization", other)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/quizzes/" + quizId).header("Authorization", other)).andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/notebooks/" + notebookId).header("Authorization", owner)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/quizzes/" + quizId).header("Authorization", owner)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/flashcards/stats").header("Authorization", owner)).andExpect(jsonPath("$.totalCards").value(0));
    }

    @Test
    void 자료가_없으면_질문과_문제집을_만들_수_없다() throws Exception {
        String bearer = bearerOf("nb-empty@studyon.dev", "빈노트");
        long notebookId = createNotebook(bearer, "빈 노트북");
        mockMvc.perform(post("/api/notebooks/" + notebookId + "/quizzes").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":3,\"difficulty\":\"EASY\",\"types\":[\"MULTIPLE_CHOICE\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NO_SOURCES"));
    }

    private long createNotebook(String bearer, String title) throws Exception {
        String body = mockMvc.perform(post("/api/notebooks").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"%s\",\"emoji\":\"📗\"}".formatted(title)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions addText(String bearer, long notebookId, String title, String text) throws Exception {
        return mockMvc.perform(post("/api/notebooks/" + notebookId + "/sources/text").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"%s\",\"text\":\"%s\"}".formatted(title, text)));
    }

    /** 영문 2쪽짜리 PDF (테스트 기본 폰트는 한글이 없어서 영어로) */
    static byte[] samplePdf() throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            String[] pages = {
                    "A process is a program in execution. Each process has its own address space and resources.",
                    "A deadlock occurs when processes wait for each other forever. Mutual exclusion is one of the four conditions."};
            for (String text : pages) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                    cs.newLineAtOffset(50, 700);
                    cs.showText(text);
                    cs.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
