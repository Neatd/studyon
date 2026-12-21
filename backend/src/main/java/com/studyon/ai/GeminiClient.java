package com.studyon.ai;

import com.studyon.coach.service.GeminiResponseParser;
import com.studyon.global.config.AppProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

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
    /** 생각 정도. 모델이 이 설정을 모르면(400) 한 번 끄고 다시 보낸 뒤 그대로 꺼 둔다 */
    private volatile String thinkingLevel;

    public GeminiClient(AppProperties properties, MeterRegistry meterRegistry) {
        this.keys = properties.coach();
        this.meterRegistry = meterRegistry;
        String level = properties.ai().thinkingLevel();
        this.thinkingLevel = level == null || level.isBlank() ? null : level.strip();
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

    /** 함께 보낼 파일 (이미지·PDF). Gemini 는 inline_data 로 받은 파일을 직접 읽는다 */
    public record InlineFile(String mimeType, byte[] data) {
    }

    /** 여러 파일(예: 필기 사진)을 함께 보내고 JSON 텍스트를 받는다. 요청 전체가 약 20MB 를 넘지 않게 호출하는 쪽에서 제한 */
    public Optional<String> generateJsonWithFiles(String feature, String systemPrompt, String userPrompt, List<InlineFile> files,
                                                  int maxOutputTokens) {
        List<Map<String, Object>> parts = new ArrayList<>();
        for (InlineFile f : files) {
            parts.add(Map.of("inline_data", Map.of("mime_type", f.mimeType(), "data", Base64.getEncoder().encodeToString(f.data()))));
        }
        parts.add(Map.of("text", userPrompt));
        return call(feature, systemPrompt, parts, 0.0, maxOutputTokens);
    }

    /** PDF 원본을 함께 보내기 (스캔본 OCR 용). Gemini 는 PDF 를 직접 읽을 수 있다 */
    public Optional<String> generateJsonWithPdf(String feature, String systemPrompt, String userPrompt, byte[] pdf, int maxOutputTokens) {
        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("inline_data", Map.of("mime_type", "application/pdf", "data", Base64.getEncoder().encodeToString(pdf))));
        parts.add(Map.of("text", userPrompt));
        return call(feature, systemPrompt, parts, 0.0, maxOutputTokens);
    }

    /**
     * 텍스트로 답을 받으며 조각이 올 때마다 onDelta 로 넘긴다 (streamGenerateContent, SSE).
     * onDelta 가 false 를 돌려주면(사용자가 중지·연결 끊김) 즉시 읽기를 멈춘다.
     * 돌려주는 값은 받은 전체 텍스트 — 중간에 실패해도 그때까지 받은 만큼은 돌려준다 (아무것도 못 받았으면 empty).
     */
    public Optional<String> streamText(String feature, String systemPrompt, String userPrompt, double temperature,
                                       int maxOutputTokens, Predicate<String> onDelta) {
        if (!enabled()) {
            return Optional.empty();
        }
        Timer.Sample sample = Timer.start(meterRegistry);
        StringBuilder full = new StringBuilder();
        String outcome = "failure";
        try {
            for (int attempt = 0; attempt < 2; attempt++) {
                int tryNo = attempt;
                outcome = restClient.post()
                        .uri("/models/{model}:streamGenerateContent?alt=sse", keys.model())
                        .header("x-goog-api-key", keys.geminiApiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userPrompt)))),
                                "generationConfig", generationConfig(null, temperature, maxOutputTokens)))
                        .exchange((request, response) -> {
                            if (response.getStatusCode().value() == 400 && thinkingLevel != null && tryNo == 0
                                    && new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8).toLowerCase().contains("thinking")) {
                                disableThinking(feature);
                                return "retry";
                            }
                            if (response.getStatusCode().isError()) {
                                log.warn("ai_stream_failed feature={} model={} status={}", feature, keys.model(), response.getStatusCode());
                                return "failure";
                            }
                            try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
                                String line;
                                while ((line = reader.readLine()) != null) {
                                    Optional<String> delta = SseData.text(line);
                                    if (delta.isEmpty()) {
                                        continue;
                                    }
                                    full.append(delta.get());
                                    if (!onDelta.test(delta.get())) {
                                        return "cancelled";
                                    }
                                }
                            }
                            return full.isEmpty() ? "empty" : "success";
                        }, true);
                if (!"retry".equals(outcome)) {
                    break;
                }
            }
        } catch (RestClientException e) {
            log.warn("ai_stream_failed feature={} model={} reason={}", feature, keys.model(), e.getMessage());
        } finally {
            log.info("ai_call feature={} model={} chars={} outcome={}", feature, keys.model(), full.length(), outcome);
            sample.stop(meterRegistry.timer("studyon.ai.call", "feature", feature, "outcome", outcome));
        }
        return full.isEmpty() ? Optional.empty() : Optional.of(full.toString());
    }

    /** Gemini SSE 의 한 줄("data: {...}")에서 텍스트 조각 꺼내기 */
    static final class SseData {

        private SseData() {
        }

        static Optional<String> text(String line) {
            if (line == null || !line.startsWith("data:")) {
                return Optional.empty();
            }
            String json = line.substring(5).strip();
            return json.isEmpty() || "[DONE]".equals(json) ? Optional.empty() : GeminiResponseParser.extractText(json);
        }
    }

    private Optional<String> call(String feature, String systemPrompt, List<Map<String, Object>> parts,
                                  double temperature, int maxOutputTokens) {
        if (!enabled()) {
            return Optional.empty();
        }
        Timer.Sample sample = Timer.start(meterRegistry);
        String outcome = "failure";
        try {
            String response;
            try {
                response = post(systemPrompt, parts, temperature, maxOutputTokens);
            } catch (HttpClientErrorException.BadRequest e) {
                if (thinkingLevel == null || !e.getResponseBodyAsString().toLowerCase().contains("thinking")) {
                    throw e;
                }
                disableThinking(feature);
                response = post(systemPrompt, parts, temperature, maxOutputTokens);
            }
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

    private String post(String systemPrompt, List<Map<String, Object>> parts, double temperature, int maxOutputTokens) {
        return restClient.post()
                .uri("/models/{model}:generateContent", keys.model())
                .header("x-goog-api-key", keys.geminiApiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                        "contents", List.of(Map.of("role", "user", "parts", parts)),
                        "generationConfig", generationConfig("application/json", temperature, maxOutputTokens)))
                .retrieve()
                .body(String.class);
    }

    /** 생성 설정. 생각 정도(thinkingLevel)가 정해져 있으면 함께 보낸다 */
    Map<String, Object> generationConfig(String responseMimeType, double temperature, int maxOutputTokens) {
        Map<String, Object> config = new LinkedHashMap<>();
        if (responseMimeType != null) {
            config.put("responseMimeType", responseMimeType);
        }
        config.put("temperature", temperature);
        config.put("maxOutputTokens", maxOutputTokens);
        String level = thinkingLevel;
        if (level != null) {
            config.put("thinkingConfig", Map.of("thinkingLevel", level));
        }
        return config;
    }

    private void disableThinking(String feature) {
        log.warn("ai_thinking_level_unsupported feature={} model={} level={} → 끄고 다시 보냄", feature, keys.model(), thinkingLevel);
        thinkingLevel = null;
    }
}
