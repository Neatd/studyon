package com.studyon.notebook.service;

import com.jayway.jsonpath.JsonPath;
import com.studyon.notebook.domain.NotebookMessageRepository;
import com.studyon.notebook.service.RagEval.Kind;
import com.studyon.notebook.service.RagEval.Question;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AI 답변 품질 평가 (실제 Gemini 호출). 정답 세트의 자료를 노트북에 올리고 질문마다 실제 API(/messages)로 물어 채점한다.
 * 비용이 들어 일반 테스트에서는 빠지고 ./gradlew aiEval 로만 돈다 (GEMINI_API_KEY 가 있을 때만).
 * GitHub Actions "AI eval" 워크플로가 매주·수동으로 실행하고 결과 표를 Summary 에 남긴다 (build/eval/AI.md).
 *
 * 채점 (질문마다 대화 기록을 지워 서로 영향이 없게)
 * - 핵심어: 답에 정답 세트의 핵심어가 모두 들었는지 / 평균 몇 %
 * - 근거 정확도: 답이 단 출처 [n] 가운데, 그 조각에 근거 문구나 핵심어가 실제로 있는 비율 (엉뚱한 출처 = 환각)
 * - 출처 없는 답: 답할 수 있는 질문인데 출처를 하나도 안 단 비율
 * - 거절: 자료에 없는 질문에 "찾을 수 없어요"로 답한 비율 (지어내지 않는지)
 */
@Tag("ai-eval")
@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY", matches = ".+")
@TestPropertySource(properties = {
        "app.coach.gemini-api-key=${GEMINI_API_KEY}",
        "app.ai.daily-limit-per-member=1000"
})
class RagAiEvalTest extends IntegrationTest {

    private static final String REFUSAL = "찾을 수 없";

    @Autowired
    private NotebookMessageRepository messageRepository;

    private record Graded(Question question, String answer, String generatedBy, double factRatio, int citations,
                          int goodCitations, boolean refused) {
    }

    @Test
    void 정답_세트로_AI_답변을_채점한다() throws Exception {
        RagEval.Golden golden;
        try (InputStream in = getClass().getResourceAsStream("/eval/rag-golden.txt")) {
            golden = RagEval.load(in);
        }
        String bearer = bearerOf("ai-eval@studyon.dev", "평가");
        String created = mockMvc.perform(post("/api/notebooks").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"평가 노트북\",\"emoji\":\"🧪\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long notebookId = ((Number) JsonPath.read(created, "$.id")).longValue();
        for (Map.Entry<String, String> doc : golden.documents().entrySet()) {
            String body = "{\"title\":%s,\"text\":%s}".formatted(json(doc.getKey()), json(doc.getValue()));
            mockMvc.perform(post("/api/notebooks/" + notebookId + "/sources/text").header("Authorization", bearer)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        }

        Map<Long, String> chunkCache = new HashMap<>();
        List<Graded> graded = new ArrayList<>();
        for (Question q : golden.questions()) {
            messageRepository.deleteAll(messageRepository.findByNotebookIdOrderByIdDesc(notebookId, PageRequest.of(0, 100)));
            String res = mockMvc.perform(post("/api/notebooks/" + notebookId + "/messages").header("Authorization", bearer)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"question\":%s}".formatted(json(q.text()))))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            String answer = JsonPath.read(res, "$.content");
            String by = JsonPath.read(res, "$.generatedBy");
            List<Number> chunkIds = JsonPath.read(res, "$.citations[*].chunkId");
            int good = 0;
            for (Number id : chunkIds) {
                String content = chunkCache.computeIfAbsent(id.longValue(), cid -> chunk(bearer, notebookId, cid));
                if (q.kind() != Kind.NONE && (content.contains(q.evidence()) || q.facts().stream().anyMatch(f -> contains(content, f)))) {
                    good++;
                }
            }
            double ratio = q.facts().isEmpty() ? 1 : q.facts().stream().filter(f -> contains(answer, f)).count() / (double) q.facts().size();
            graded.add(new Graded(q, answer, by, ratio, chunkIds.size(), good, answer.contains(REFUSAL)));
        }

        String report = report(graded);
        Path out = Path.of("build", "eval", "AI.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, report, StandardCharsets.UTF_8);
        System.out.println(report);

        List<Graded> answerable = graded.stream().filter(g -> g.question().kind() != Kind.NONE).toList();
        List<Graded> none = graded.stream().filter(g -> g.question().kind() == Kind.NONE).toList();
        assertThat(graded.stream().filter(g -> "AI".equals(g.generatedBy())).count()).as("AI 로 답한 문항 (키·사용량 확인)")
                .isGreaterThanOrEqualTo(graded.size() * 9L / 10);
        assertThat(avg(answerable.stream().mapToDouble(Graded::factRatio).toArray())).as("핵심어 평균").isGreaterThanOrEqualTo(0.75);
        assertThat(citationPrecision(answerable)).as("근거 정확도").isGreaterThanOrEqualTo(0.85);
        assertThat(none.stream().filter(Graded::refused).count()).as("자료에 없는 질문 거절").isGreaterThanOrEqualTo(none.size() - 1L);
    }

    private String chunk(String bearer, long notebookId, long chunkId) {
        try {
            String body = mockMvc.perform(get("/api/notebooks/" + notebookId + "/chunks/" + chunkId).header("Authorization", bearer))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            return JsonPath.read(body, "$.content");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String report(List<Graded> graded) {
        List<Graded> answerable = graded.stream().filter(g -> g.question().kind() != Kind.NONE).toList();
        List<Graded> none = graded.stream().filter(g -> g.question().kind() == Kind.NONE).toList();
        StringBuilder md = new StringBuilder("## AI 답변 품질 (실제 Gemini, 정답 세트 ").append(graded.size()).append("문항)\n\n");
        md.append("| 질문 종류 | 문항 | 핵심어 모두 | 핵심어 평균 | 근거 정확도 | 출처 없는 답 |\n|---|---:|---:|---:|---:|---:|\n");
        for (Kind kind : List.of(Kind.SAME, Kind.PARA)) {
            List<Graded> rs = graded.stream().filter(g -> g.question().kind() == kind).toList();
            md.append(String.format("| %s | %d | %.0f%% | %.0f%% | %.0f%% | %d |%n", kind == Kind.SAME ? "자료와 같은 낱말" : "다른 말로 바꿔 물음",
                    rs.size(), rs.stream().filter(g -> g.factRatio() >= 1).count() * 100.0 / Math.max(1, rs.size()),
                    avg(rs.stream().mapToDouble(Graded::factRatio).toArray()) * 100, citationPrecision(rs) * 100,
                    rs.stream().filter(g -> g.citations() == 0).count()));
        }
        md.append(String.format("%n- 자료에 없는 질문 %d개 중 \"찾을 수 없어요\"로 거절: **%d개**%n", none.size(),
                none.stream().filter(Graded::refused).count()));
        md.append(String.format("- AI 가 아닌 오프라인 답으로 대신한 문항: %d개 (사용량·형식 오류)%n%n",
                graded.stream().filter(g -> !"AI".equals(g.generatedBy())).count()));
        List<Graded> weak = graded.stream().filter(g -> g.question().kind() == Kind.NONE ? !g.refused()
                : g.factRatio() < 1 || g.goodCitations() < g.citations() || g.citations() == 0).toList();
        if (!weak.isEmpty()) {
            md.append("<details><summary>살펴볼 답 ").append(weak.size()).append("개</summary>\n\n| 질문 | 문제 | 답 (앞부분) |\n|---|---|---|\n");
            for (Graded g : weak) {
                String why = g.question().kind() == Kind.NONE ? "자료에 없는데 답함"
                        : (g.factRatio() < 1 ? "핵심어 " + Math.round(g.factRatio() * 100) + "% " : "")
                        + (g.citations() == 0 ? "출처 없음" : g.goodCitations() < g.citations() ? "엉뚱한 출처 " + (g.citations() - g.goodCitations()) + "개" : "");
                String head = g.answer().replace("\n", " ").replace("|", "/");
                md.append("| ").append(g.question().text()).append(" | ").append(why.strip()).append(" | ")
                        .append(head.length() > 90 ? head.substring(0, 90) + "…" : head).append(" |\n");
            }
            md.append("\n</details>\n");
        }
        return md.toString();
    }

    private static double citationPrecision(List<Graded> rs) {
        int all = rs.stream().mapToInt(Graded::citations).sum();
        return all == 0 ? 0 : rs.stream().mapToInt(Graded::goodCitations).sum() / (double) all;
    }

    private static double avg(double[] values) {
        double sum = 0;
        for (double v : values) {
            sum += v;
        }
        return values.length == 0 ? 0 : sum / values.length;
    }

    private static boolean contains(String text, String fact) {
        String t = text.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        return t.contains(fact.toLowerCase(Locale.ROOT).replaceAll("\\s+", ""));
    }

    private static String json(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.append('"').toString();
    }
}
