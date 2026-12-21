package com.studyon.quiz;

import com.studyon.quiz.domain.QuestionType;
import com.studyon.quiz.service.AnswerChecker;
import com.studyon.quiz.service.GeneratedQuestion;
import com.studyon.quiz.service.QuizParser;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class QuizParserTest {

    @Test
    void AI_가_만든_문제를_검증해_이상한_문제는_버린다() {
        Map<String, Object> root = Map.of("questions", List.of(
                Map.of("type", "MULTIPLE_CHOICE", "question", "트랜잭션의 성질이 아닌 것은?",
                        "choices", List.of("① 원자성", "② 일관성", "③ 확장성", "④ 지속성"), "answer", "3", "source", 2),
                Map.of("type", "TRUE_FALSE", "question", "인덱스는 삽입 비용을 줄인다.", "answer", "거짓", "source", 99),
                Map.of("type", "SHORT_ANSWER", "question", "중복을 줄이려 릴레이션을 분해하는 과정은?", "answer", "정규화|normalization"),
                Map.of("type", "MULTIPLE_CHOICE", "question", "보기가 겹치는 문제", "choices", List.of("a", "a", "b", "c"), "answer", "a"),
                Map.of("type", "MULTIPLE_CHOICE", "question", "정답이 보기에 없는 문제", "choices", List.of("a", "b", "c", "d"), "answer", "e"),
                Map.of("type", "ESSAY", "question", "지원하지 않는 유형", "answer", "..."),
                Map.of("type", "TRUE_FALSE", "question", "인덱스는 삽입 비용을 줄인다.", "answer", "X")));

        List<GeneratedQuestion> parsed = QuizParser.parse(root, 6, 10, EnumSet.allOf(QuestionType.class));

        assertThat(parsed).hasSize(3);
        GeneratedQuestion mc = parsed.getFirst();
        assertThat(mc.choices()).containsExactly("원자성", "일관성", "확장성", "지속성"); // 번호 표시 제거
        assertThat(mc.answer()).isEqualTo("확장성");                                     // "3" → 보기 문장
        assertThat(mc.sourceNumber()).isEqualTo(2);
        assertThat(parsed.get(1).answer()).isEqualTo("X");                                // "거짓" → X
        assertThat(parsed.get(1).sourceNumber()).isZero();                                // 준 적 없는 근거 번호 제거
    }

    @Test
    void 요청하지_않은_유형과_개수_초과는_뺀다() {
        Map<String, Object> root = Map.of("questions", List.of(
                Map.of("type", "TRUE_FALSE", "question", "첫 번째 OX 문제", "answer", "O"),
                Map.of("type", "SHORT_ANSWER", "question", "첫 번째 단답 문제", "answer", "답"),
                Map.of("type", "TRUE_FALSE", "question", "두 번째 OX 문제", "answer", "X")));
        assertThat(QuizParser.parse(root, 3, 1, EnumSet.of(QuestionType.TRUE_FALSE))).hasSize(1);
    }

    @Test
    void 단답형은_띄어쓰기_대소문자와_여러_표현을_허용해_채점한다() {
        assertThat(AnswerChecker.isCorrect(QuestionType.SHORT_ANSWER, "정규화|normalization", "Normalization ")).isTrue();
        assertThat(AnswerChecker.isCorrect(QuestionType.SHORT_ANSWER, "정규화|normalization", "정 규 화.")).isTrue();
        assertThat(AnswerChecker.isCorrect(QuestionType.SHORT_ANSWER, "정규화", "반정규화")).isFalse();
        assertThat(AnswerChecker.isCorrect(QuestionType.TRUE_FALSE, "X", "x")).isTrue();
        assertThat(AnswerChecker.isCorrect(QuestionType.MULTIPLE_CHOICE, "확장성", "원자성")).isFalse();
        assertThat(AnswerChecker.isCorrect(QuestionType.MULTIPLE_CHOICE, "확장성", null)).isFalse();
    }

    @Test
    void 개념_이름은_짧은_명사만_받는다() {
        assertThat(QuizParser.concept("  2단계   잠금 규약 ")).isEqualTo("2단계 잠금 규약");
        assertThat(QuizParser.concept("이 문제는 트랜잭션의 성질을 묻는 문제입니다.")).isNull(); // 문장
        assertThat(QuizParser.concept("가".repeat(31))).isNull();
        assertThat(QuizParser.concept(null)).isNull();
        java.util.Map<String, Object> q = java.util.Map.of("type", "TRUE_FALSE", "question", "인덱스는 쓰기를 빠르게 한다.",
                "answer", "X", "concept", "인덱스");
        assertThat(QuizParser.parseOne(q, 3).concept()).isEqualTo("인덱스");
    }
}
