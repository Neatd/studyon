package com.studyon.coach;

import com.studyon.coach.service.CoachAdvice;
import com.studyon.coach.service.GeminiResponseParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** LLM 출력 가드레일 단위 테스트 (네트워크 없이) */
class GeminiResponseParserTest {

    private static final String VALID_ADVICE = """
            {"headline":"꾸준함이 빛나는 한 주","summary":"5일 동안 공부했어요.",
             "strengths":["5일 연속 학습"],"improvements":["세션을 조금 더 길게"],
             "postureTips":["모니터를 눈높이로"],"nextWeekPlan":["하루 90분","50분마다 스트레칭"]}
            """;

    @Test
    @DisplayName("generateContent 응답에서 텍스트와 토큰 수를 꺼낸다")
    void extractText() {
        String response = """
                {"candidates":[{"content":{"role":"model","parts":[{"text":"{\\"a\\":"},{"text":"1}"}]}}],
                 "usageMetadata":{"promptTokenCount":300,"totalTokenCount":512}}
                """;
        assertThat(GeminiResponseParser.extractText(response)).contains("{\"a\":1}");
        assertThat(GeminiResponseParser.totalTokens(response)).isEqualTo(512);
    }

    @Test
    @DisplayName("후보가 없거나(안전 필터 차단 등) JSON 이 아니면 empty")
    void extractTextFailures() {
        assertThat(GeminiResponseParser.extractText("{\"candidates\":[]}")).isEmpty();
        assertThat(GeminiResponseParser.extractText("not json")).isEmpty();
    }

    @Test
    @DisplayName("올바른 JSON 은 CoachAdvice 로 변환, 코드 블록(```json)으로 감싸도 처리")
    void parseValidAdvice() {
        Optional<CoachAdvice> advice = GeminiResponseParser.parseAdvice(VALID_ADVICE);
        assertThat(advice).isPresent();
        assertThat(advice.get().nextWeekPlan()).hasSize(2);

        assertThat(GeminiResponseParser.parseAdvice("```json\n" + VALID_ADVICE + "\n```")).isPresent();
    }

    @Test
    @DisplayName("필드 누락, 잘못된 타입, 너무 긴 값, 항목 6개 이상이면 거부 (규칙 기반으로 대체)")
    void rejectInvalidAdvice() {
        assertThat(GeminiResponseParser.parseAdvice("{\"headline\":\"제목만\"}")).isEmpty();
        assertThat(GeminiResponseParser.parseAdvice(VALID_ADVICE.replace("[\"5일 연속 학습\"]", "\"문자열\""))).isEmpty();
        assertThat(GeminiResponseParser.parseAdvice(VALID_ADVICE.replace("꾸준함이 빛나는 한 주", "가".repeat(200)))).isEmpty();
        assertThat(GeminiResponseParser.parseAdvice(
                VALID_ADVICE.replace("[\"5일 연속 학습\"]", "[\"1\",\"2\",\"3\",\"4\",\"5\",\"6\"]"))).isEmpty();
    }
}
