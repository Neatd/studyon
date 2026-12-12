package com.studyon.ai;

import com.studyon.coach.service.GeminiResponseParser;
import com.studyon.global.config.AppProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * AI 노트북용 Gemini 호출 (REST generateContent, JSON 응답 모드).
 * 응답은 문자열(JSON 텍스트)로만 돌려주고, 해석·검증은 기능별 파서가 맡는다 → LLM 출력을 그대로 믿지 않는다.
 * 실패(키 없음·타임아웃·4xx/5xx)는 empty 로 돌려주고 호출한 쪽이 오프라인 방식으로 대체한다.
 */
@Slf4j
@Component
public class GeminiClient {

    private final AppProperties.Coach keys;
    private final RestClient restClient;
    private final MeterRegistry meterRegistry;

    public GeminiClient(AppProperties properties, MeterRegistry meterRegistry) {
        this.keys = properties.coach();
        this.meterRegistry = meterRegistry;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(properties.ai().timeout());
        this.restClient = RestClient.builder().baseUrl(keys.baseUrl()).requestFactory(factory).build();
    }

    public boolean enabled() {
        return keys.aiEnabled();
    }

    /** 텍스트 프롬프트 → JSON 텍스트 */
    public Optional<String> generateJson(String feature, String systemPrompt, String userPrompt, double temperature, int maxOutputTokens) {
        return call(feature, systemPrompt, List.of(Map.of("text", userPrompt)), temperature, maxOutputTokens);
    }

    /** PDF 원본을 함께 보내기 (스캔본 OCR 용). Gemini 는 PDF 를 직접 읽을 수 있다 */
    public Optional<String> generateJsonWithPdf(String feature, String systemPrompt, String userPrompt, byte[] pdf, int maxOutputTokens) {
        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("inline_data", Map.of("mime_type", "application/pdf", "data", Base64.getEncoder().encodeToString(pdf))));
        parts.add(Map.of("text", userPrompt));
        return call(feature, systemPrompt, parts, 0.0, maxOutputTokens);
    }

    private Optional<String> call(String feature, String systemPrompt, List<Map<String, Object>> parts,
                                  double temperature, int maxOutputTokens) {
        if (!enabled()) {
            return Optional.empty();
        }
        Timer.Sample sample = Timer.start(meterRegistry);
        String outcome = "failure";
        try {
            String response = restClient.post()
                    .uri("/models/{model}:generateContent", keys.model())
                    .header("x-goog-api-key", keys.geminiApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                            "contents", List.of(Map.of("role", "user", "parts", parts)),
                            "generationConfig", Map.of(
                                    "responseMimeType", "application/json",
                                    "temperature", temperature,
                                    "maxOutputTokens", maxOutputTokens)))
                    .retrieve()
                    .body(String.class);
            if (response == null) {
                return Optional.empty();
            }
            Optional<String> text = GeminiResponseParser.extractText(response);
            outcome = text.isPresent() ? "success" : "empty";
            log.info("ai_call feature={} model={} tokens={} outcome={}", feature, keys.model(),
                    GeminiResponseParser.totalTokens(response), outcome);
            return text;
        } catch (RestClientException e) {
            log.warn("ai_call_failed feature={} model={} reason={}", feature, keys.model(), e.getMessage());
            return Optional.empty();
        } finally {
            sample.stop(meterRegistry.timer("studyon.ai.call", "feature", feature, "outcome", outcome));
        }
    }
}
