package com.studyon.ai;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Gemini 스트리밍(SSE) 응답 한 줄 해석 */
class GeminiSseDataTest {

    @Test
    void data_줄에서_텍스트_조각을_꺼낸다() {
        String line = "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"인덱스는 \"}],\"role\":\"model\"}}]}";
        assertThat(GeminiClient.SseData.text(line)).contains("인덱스는 ");
    }

    @Test
    void 텍스트가_없는_줄은_건너뛴다() {
        assertThat(GeminiClient.SseData.text("")).isEmpty();
        assertThat(GeminiClient.SseData.text(": keep-alive")).isEmpty();
        assertThat(GeminiClient.SseData.text("data: [DONE]")).isEmpty();
        // 마지막 조각은 사용량만 있고 텍스트가 없을 수 있다
        assertThat(GeminiClient.SseData.text("data: {\"candidates\":[{\"finishReason\":\"STOP\"}],\"usageMetadata\":{}}")).isEmpty();
        assertThat(GeminiClient.SseData.text("data: {깨진 JSON")).isEmpty();
    }
}
