package com.studyon.coach.service;

import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Gemini 응답 해석 + 출력 검증 (가드레일)
 *
 * LLM 출력은 형식이 깨지거나, 너무 길거나, 필드가 빠질 수 있으므로 그대로 믿지 않는다.
 * 검증을 통과하지 못하면 empty 를 돌려주고, 호출한 쪽에서 규칙 기반 리포트로 대체한다.
 */
public final class GeminiResponseParser {

    static final int MAX_ITEMS = 5;
    static final int MAX_ITEM_LENGTH = 200;
    static final int MAX_HEADLINE_LENGTH = 120;
    static final int MAX_SUMMARY_LENGTH = 600;

    private static final JsonParser JSON = JsonParserFactory.getJsonParser();

    private GeminiResponseParser() {
    }

    /** generateContent 응답에서 첫 번째 후보의 텍스트를 꺼낸다 */
    public static Optional<String> extractText(String responseJson) {
        try {
            Map<String, Object> root = JSON.parseMap(responseJson);
            if (!(root.get("candidates") instanceof List<?> candidates) || candidates.isEmpty()) {
                return Optional.empty();
            }
            if (!(candidates.getFirst() instanceof Map<?, ?> candidate)
                    || !(candidate.get("content") instanceof Map<?, ?> content)
                    || !(content.get("parts") instanceof List<?> parts)) {
                return Optional.empty();
            }
            StringBuilder text = new StringBuilder();
            for (Object part : parts) {
                if (part instanceof Map<?, ?> p && p.get("text") instanceof String t) {
                    text.append(t);
                }
            }
            return text.isEmpty() ? Optional.empty() : Optional.of(text.toString());
        } catch (IllegalArgumentException e) { // JsonParseException 포함
            return Optional.empty();
        }
    }

    /** 응답의 토큰 사용량 (로그/지표용). 없으면 -1 */
    public static long totalTokens(String responseJson) {
        try {
            Map<String, Object> root = JSON.parseMap(responseJson);
            if (root.get("usageMetadata") instanceof Map<?, ?> usage && usage.get("totalTokenCount") instanceof Number n) {
                return n.longValue();
            }
        } catch (IllegalArgumentException e) { // JsonParseException 포함
            // 무시
        }
        return -1;
    }

    /** 모델이 만든 JSON 텍스트를 CoachAdvice 로 변환하고 검증한다 */
    public static Optional<CoachAdvice> parseAdvice(String text) {
        String json = stripCodeFence(text);
        Map<String, Object> map;
        try {
            map = JSON.parseMap(json);
        } catch (IllegalArgumentException e) { // JsonParseException 포함
            return Optional.empty();
        }
        String headline = string(map.get("headline"), MAX_HEADLINE_LENGTH);
        String summary = string(map.get("summary"), MAX_SUMMARY_LENGTH);
        List<String> strengths = list(map.get("strengths"));
        List<String> improvements = list(map.get("improvements"));
        List<String> postureTips = list(map.get("postureTips"));
        List<String> plan = list(map.get("nextWeekPlan"));
        if (headline == null || summary == null || strengths == null || improvements == null
                || postureTips == null || plan == null || plan.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new CoachAdvice(headline, summary, strengths, improvements, postureTips, plan));
    }

    private static String stripCodeFence(String text) {
        String t = text.trim();
        if (t.startsWith("```")) {
            int firstNewline = t.indexOf('\n');
            int lastFence = t.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                t = t.substring(firstNewline + 1, lastFence).trim();
            }
        }
        return t;
    }

    private static String string(Object value, int maxLength) {
        if (!(value instanceof String s) || s.isBlank() || s.length() > maxLength) {
            return null;
        }
        return s.trim();
    }

    /** 문자열 배열만 허용, 최대 5개, 각 항목 200자 이하. 형식이 다르면 null */
    private static List<String> list(Object value) {
        if (!(value instanceof List<?> raw) || raw.size() > MAX_ITEMS) {
            return null;
        }
        List<String> result = new ArrayList<>();
        for (Object item : raw) {
            String s = string(item, MAX_ITEM_LENGTH);
            if (s == null) {
                return null;
            }
            result.add(s.replace('\n', ' '));
        }
        return result;
    }
}
