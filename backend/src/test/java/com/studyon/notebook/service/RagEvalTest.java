package com.studyon.notebook.service;

import com.studyon.notebook.service.RagEval.Result;
import com.studyon.notebook.service.RagEval.Summary;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 검색·오프라인 답 품질 회귀 방지. 정답 세트(rag-golden.txt)로 매 CI 마다 채점하고,
 * 점수가 아래 기준 밑으로 떨어지면 실패한다. 결과 표는 build/eval/RAG.md (CI Summary 에 붙음).
 *
 * 기준은 측정한 현재 값(2026-12-22: 적중@1 95%, MRR 0.97, 오프라인 답 77%)보다 조금 낮게 잡았다.
 * 검색·문장 고르기를 바꿀 때 점수가 오르면 기준도 올린다.
 */
class RagEvalTest {

    @Test
    void 정답_세트로_검색과_오프라인_답_품질을_채점한다() throws Exception {
        RagEval.Golden golden;
        try (InputStream in = getClass().getResourceAsStream("/eval/rag-golden.txt")) {
            golden = RagEval.load(in);
        }
        List<Result> results = RagEval.run(golden);
        Summary s = RagEval.summarize(results, RagEval.chunks(golden).size());

        Path out = Path.of("build", "eval", "RAG.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, RagEval.report(s, results), StandardCharsets.UTF_8);

        assertThat(golden.questions()).hasSizeGreaterThanOrEqualTo(40);
        assertThat(s.hit1()).as("적중@1").isGreaterThanOrEqualTo(0.90);
        assertThat(s.hitK()).as("적중@" + RagEval.K + " (AI 에 넘기는 조각 안에 근거가 있는 비율)").isGreaterThanOrEqualTo(0.97);
        assertThat(s.mrr()).as("MRR").isGreaterThanOrEqualTo(0.93);
        assertThat(s.offlineFact()).as("오프라인 답 핵심어 포함률").isGreaterThanOrEqualTo(0.72);
    }
}
