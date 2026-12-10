package com.studyon.coach.service;

import com.studyon.global.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Gemini REST API 로 코치 리포트를 생성한다. (SDK 없이 generateContent 를 직접 호출)
 *
 * - 프롬프트에는 서버가 계산한 숫자만 넣는다. 닉네임/게시글 같은 사용자 입력을 넣지 않아 프롬프트 인젝션 여지를 없앤다.
 * - JSON 응답 모드 + 출력 검증(GeminiResponseParser). 실패하면 empty → 규칙 기반 리포트로 대체.
 * - 타임아웃을 짧게 두어 외부 API 장애가 사용자 요청을 오래 붙잡지 않게 한다.
 */
@Slf4j
@Component
public class GeminiCoach {

    static final String SYSTEM_PROMPT = """
            너는 온라인 스터디 서비스의 학습 습관 코치야.
            규칙:
            1. 사용자가 준 통계 숫자만 근거로 말하고, 통계에 없는 숫자나 사실을 지어내지 마.
            2. 의학적 진단이나 치료를 말하지 마. 자세는 생활 습관 수준의 조언만 해.
            3. 친근한 한국어 존댓말(~해요)로, 구체적이고 실천 가능한 행동을 제안해.
            4. 아래 JSON 형식으로만 답해. 다른 텍스트는 쓰지 마.
            {
              "headline": "한 줄 요약 (60자 이내)",
              "summary": "2~3문장 총평",
              "strengths": ["잘한 점 1~3개"],
              "improvements": ["개선할 점 1~3개"],
              "postureTips": ["자세 조언 1~3개"],
              "nextWeekPlan": ["다음 주 실천 계획 2~4개"]
            }
            """;

    private final AppProperties.Coach properties;
    private final RestClient restClient;

    public GeminiCoach(AppProperties appProperties) {
        this.properties = appProperties.coach();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(properties.timeout());
        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(factory)
                .build();
    }

    public boolean enabled() {
        return properties.aiEnabled();
    }

    public String model() {
        return properties.model();
    }

    /** 리포트 생성. 키가 없거나 호출/검증이 실패하면 empty */
    public Optional<CoachAdvice> advise(CoachStats stats) {
        if (!enabled()) {
            return Optional.empty();
        }
        long started = System.nanoTime();
        try {
            String response = restClient.post()
                    .uri("/models/{model}:generateContent", properties.model())
                    .header("x-goog-api-key", properties.geminiApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody(stats))
                    .retrieve()
                    .body(String.class);
            long elapsedMs = Duration.ofNanos(System.nanoTime() - started).toMillis();
            if (response == null) {
                return Optional.empty();
            }
            Optional<CoachAdvice> advice = GeminiResponseParser.extractText(response)
                    .flatMap(GeminiResponseParser::parseAdvice);
            log.info("coach_ai model={} latency_ms={} tokens={} valid={}",
                    properties.model(), elapsedMs, GeminiResponseParser.totalTokens(response), advice.isPresent());
            return advice;
        } catch (RestClientException e) {
            log.warn("coach_ai_failed model={} reason={}", properties.model(), e.getMessage());
            return Optional.empty();
        }
    }

    Map<String, Object> requestBody(CoachStats stats) {
        return Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", SYSTEM_PROMPT))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userPrompt(stats))))),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "temperature", 0.4,
                        "maxOutputTokens", 1024));
    }

    /** 통계를 사람이 읽는 형태의 줄 목록으로 (숫자만 포함) */
    static String userPrompt(CoachStats s) {
        String issues = s.topIssues().isEmpty() ? "없음"
                : s.topIssues().stream().map(i -> i.label() + " " + i.count() + "회").collect(Collectors.joining(", "));
        return """
                최근 7일 학습 통계:
                - 총 집중 시간: %d분 (그 전 7일: %d분)
                - 공부한 날: 7일 중 %d일, 집중 세션 %d회, 세션당 평균 %d분
                - 하루 목표: %d분, 목표 달성한 날: %d일
                - 현재 연속 학습일: %d일
                - 자세 점수(바른 자세 시간 비율): %s (그 전 7일: %s)
                - 자세 경고 총 %d회, 많이 나온 자세 문제: %s
                - 가장 많이 집중한 시작 시각: %s
                - 일별 집중 시간(분, 오래된 날부터): %s
                이 통계를 바탕으로 코칭 리포트를 JSON 으로 작성해줘.
                """.formatted(
                s.totalFocusMinutes(), s.previousTotalFocusMinutes(),
                s.studyDays(), s.sessions(), s.averageSessionMinutes(),
                s.dailyGoalMinutes(), s.goalAchievedDays(),
                s.currentStreak(),
                s.postureScore() == null ? "기록 없음" : s.postureScore() + "점",
                s.previousPostureScore() == null ? "기록 없음" : s.previousPostureScore() + "점",
                s.postureWarnings(), issues,
                s.bestHour() == null ? "기록 없음" : s.bestHour() + "시",
                s.dailyMinutes());
    }
}
