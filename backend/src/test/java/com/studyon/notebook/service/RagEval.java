package com.studyon.notebook.service;

import com.studyon.notebook.text.Bm25Index;
import com.studyon.notebook.text.OfflineKit;
import com.studyon.notebook.text.TextChunker;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AI 노트북 검색(RAG 의 R) 품질 평가. 앱과 같은 조각 나누기(TextChunker)·검색(Bm25Index)·오프라인 답(OfflineKit)을 그대로 쓴다.
 * 정답 세트: src/test/resources/eval/rag-golden.txt (자료 + 질문 + 근거 문구 + 핵심어)
 *
 * 지표
 * - 적중@k: 상위 k개 조각 안에 근거 문구가 든 조각이 있는 비율 (k = 1, 3, 그리고 앱이 실제로 AI 에 넘기는 개수)
 * - MRR: 근거 조각이 몇 번째에 나왔는지의 역수 평균 (1등이면 1, 2등이면 0.5 …)
 * - 오프라인 답 핵심어: AI 없이 보여 주는 문장들(앱과 같은 OfflineKit.answerSentences)에 핵심어가 하나라도 들었는지
 * - 자료에 없는 질문: 검색이 엉뚱한 조각을 가져오는지 (가장 높은 점수가 답할 수 있는 질문보다 낮아야 구분 가능)
 */
public final class RagEval {

    public static final int K = NotebookChatService.RETRIEVE;

    public enum Kind { SAME, PARA, NONE }

    public record Question(Kind kind, String text, String evidence, List<String> facts) {
    }

    public record Golden(Map<String, String> documents, List<Question> questions) {
    }

    public record Chunk(String document, String content) {
    }

    /** rank: 근거 조각의 순위 (1부터, 못 찾으면 0). topScore: 1등 조각의 점수 */
    public record Result(Question question, int rank, double topScore, String offlineSentence, boolean offlineHasFact) {
    }

    public record Summary(int questions, Map<Kind, double[]> byKind, double hit1, double hit3, double hitK, double mrr,
                          double offlineFact, double maxNoneScore, double minAnswerableScore, int chunks) {
    }

    public static Golden load(InputStream in) throws IOException {
        Map<String, StringBuilder> docs = new LinkedHashMap<>();
        List<Question> questions = new ArrayList<>();
        String current = null;
        boolean inQuestions = false;
        for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
            if (line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("=== 문서: ")) {
                current = line.substring("=== 문서: ".length()).strip();
                docs.put(current, new StringBuilder());
                inQuestions = false;
            } else if (line.startsWith("=== 질문")) {
                inQuestions = true;
            } else if (inQuestions) {
                if (line.isBlank()) {
                    continue;
                }
                String[] f = Arrays.stream(line.split("\\|")).map(String::strip).toArray(String[]::new);
                Kind kind = Kind.valueOf(f[0].toUpperCase(Locale.ROOT));
                List<String> facts = kind == Kind.NONE ? List.of() : Arrays.stream(f[3].split(",")).map(String::strip).toList();
                questions.add(new Question(kind, f[1], kind == Kind.NONE ? null : f[2], facts));
            } else if (current != null) {
                docs.get(current).append(line).append('\n');
            }
        }
        Map<String, String> out = new LinkedHashMap<>();
        docs.forEach((k, v) -> out.put(k, v.toString().strip()));
        return new Golden(out, questions);
    }

    /** 노트북에 자료를 올릴 때처럼 문서마다 조각낸다 */
    public static List<Chunk> chunks(Golden golden) {
        List<Chunk> out = new ArrayList<>();
        golden.documents().forEach((title, text) ->
                TextChunker.chunk(List.of(text), false).forEach(c -> out.add(new Chunk(title, c.content()))));
        return out;
    }

    public static List<Result> run(Golden golden) {
        List<Chunk> chunks = chunks(golden);
        Bm25Index index = new Bm25Index(chunks.stream().map(Chunk::content).toList());
        List<Result> results = new ArrayList<>();
        for (Question q : golden.questions()) {
            List<Bm25Index.Hit> hits = index.search(q.text(), K);
            int rank = 0;
            if (q.evidence() != null) {
                for (int i = 0; i < hits.size(); i++) {
                    if (chunks.get(hits.get(i).index()).content().contains(q.evidence())) {
                        rank = i + 1;
                        break;
                    }
                }
            }
            double top = hits.isEmpty() ? 0 : hits.get(0).score();
            // 앱의 오프라인 답(NotebookChatService.offlineAnswer)과 같은 방법: 상위 조각들에서 문장 고르기
            List<String> topChunks = hits.stream().limit(NotebookChatService.OFFLINE_CHUNKS)
                    .map(h -> chunks.get(h.index()).content()).toList();
            String sentence = String.join(" / ", OfflineKit.answerSentences(topChunks, q.text(), NotebookChatService.OFFLINE_CHUNKS)
                    .stream().map(OfflineKit.Pick::sentence).toList());
            boolean fact = q.facts().stream().anyMatch(f -> sentence.toLowerCase(Locale.ROOT).contains(f.toLowerCase(Locale.ROOT)));
            results.add(new Result(q, rank, top, sentence, fact));
        }
        return results;
    }

    public static Summary summarize(List<Result> results, int chunks) {
        List<Result> answerable = results.stream().filter(r -> r.question().kind() != Kind.NONE).toList();
        Map<Kind, double[]> byKind = new LinkedHashMap<>();
        for (Kind kind : List.of(Kind.SAME, Kind.PARA)) {
            List<Result> rs = results.stream().filter(r -> r.question().kind() == kind).toList();
            byKind.put(kind, new double[]{rs.size(), rate(rs, 1), rate(rs, 3), rate(rs, K), mrr(rs)});
        }
        double offline = answerable.stream().filter(Result::offlineHasFact).count() / (double) Math.max(1, answerable.size());
        double maxNone = results.stream().filter(r -> r.question().kind() == Kind.NONE).mapToDouble(Result::topScore).max().orElse(0);
        double minAns = answerable.stream().filter(r -> r.rank() > 0).mapToDouble(Result::topScore).min().orElse(0);
        return new Summary(results.size(), byKind, rate(answerable, 1), rate(answerable, 3), rate(answerable, K), mrr(answerable),
                offline, maxNone, minAns, chunks);
    }

    private static double rate(List<Result> rs, int k) {
        return rs.stream().filter(r -> r.rank() > 0 && r.rank() <= k).count() / (double) Math.max(1, rs.size());
    }

    private static double mrr(List<Result> rs) {
        return rs.stream().mapToDouble(r -> r.rank() == 0 ? 0 : 1.0 / r.rank()).sum() / Math.max(1, rs.size());
    }

    public static String report(Summary s, List<Result> results) {
        StringBuilder md = new StringBuilder();
        md.append("## AI 노트북 검색 품질 (정답 세트 ").append(s.questions()).append("문항, 조각 ").append(s.chunks()).append("개)\n\n");
        md.append("| 질문 종류 | 문항 | 적중@1 | 적중@3 | 적중@").append(K).append(" | MRR |\n|---|---:|---:|---:|---:|---:|\n");
        s.byKind().forEach((kind, v) -> md.append(String.format("| %s | %.0f | %.0f%% | %.0f%% | %.0f%% | %.2f |%n",
                kind == Kind.SAME ? "자료와 같은 낱말" : "다른 말로 바꿔 물음", v[0], v[1] * 100, v[2] * 100, v[3] * 100, v[4])));
        md.append(String.format("| **전체 (답할 수 있는 질문)** | %d | **%.0f%%** | **%.0f%%** | **%.0f%%** | **%.2f** |%n%n",
                results.stream().filter(r -> r.question().kind() != Kind.NONE).count(), s.hit1() * 100, s.hit3() * 100, s.hitK() * 100, s.mrr()));
        md.append(String.format("- AI 없이 답할 때 보여 주는 문장에 핵심어가 든 비율 (오프라인 답): **%.0f%%**%n", s.offlineFact() * 100));
        md.append(String.format("- 자료에 없는 질문의 최고 검색 점수 %.2f vs 답할 수 있는 질문의 최저 점수 %.2f → %s%n%n", s.maxNoneScore(),
                s.minAnswerableScore(), s.maxNoneScore() < s.minAnswerableScore() ? "점수만으로 구분 가능" : "점수만으로는 구분 불가 (AI 가 \"찾을 수 없어요\"로 거르는 게 중요)"));
        List<Result> misses = results.stream().filter(r -> r.question().kind() != Kind.NONE && r.rank() != 1).toList();
        if (!misses.isEmpty()) {
            md.append("<details><summary>1등으로 못 찾은 질문 ").append(misses.size()).append("개</summary>\n\n| 질문 | 근거 순위 |\n|---|---:|\n");
            misses.forEach(r -> md.append("| ").append(r.question().text()).append(" | ").append(r.rank() == 0 ? "못 찾음" : r.rank() + "등").append(" |\n"));
            md.append("\n</details>\n");
        }
        return md.toString();
    }
}
