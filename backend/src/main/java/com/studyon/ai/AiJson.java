package com.studyon.ai;

import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * LLM 이 돌려준 JSON 텍스트를 안전하게 꺼내는 도우미.
 * 코드 블록(```json)으로 감싸 오거나 필드 타입이 틀려도 예외 대신 empty / 기본값을 돌려준다.
 */
public final class AiJson {

    private static final JsonParser JSON = JsonParserFactory.getJsonParser();

    private AiJson() {
    }

    public static Optional<Map<String, Object>> parseObject(String text) {
        try {
            return Optional.of(JSON.parseMap(stripFence(text)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static String string(Map<?, ?> map, String key, int maxLength) {
        if (!(map.get(key) instanceof String s)) {
            return null;
        }
        String trimmed = s.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }

    public static List<Map<?, ?>> objects(Map<?, ?> map, String key) {
        List<Map<?, ?>> out = new ArrayList<>();
        if (map.get(key) instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) {
                    out.add(m);
                }
            }
        }
        return out;
    }

    public static List<String> strings(Map<?, ?> map, String key, int maxItems, int maxLength) {
        List<String> out = new ArrayList<>();
        if (map.get(key) instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof String s && !s.isBlank() && out.size() < maxItems) {
                    String t = s.strip();
                    out.add(t.length() > maxLength ? t.substring(0, maxLength) : t);
                }
            }
        }
        return out;
    }

    public static List<Integer> ints(Map<?, ?> map, String key) {
        List<Integer> out = new ArrayList<>();
        if (map.get(key) instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Number n) {
                    out.add(n.intValue());
                }
            }
        } else if (map.get(key) instanceof Number n) {
            out.add(n.intValue());
        }
        return out;
    }

    static String stripFence(String text) {
        String t = text == null ? "" : text.strip();
        if (t.startsWith("```")) {
            int firstNewline = t.indexOf('\n');
            int lastFence = t.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                t = t.substring(firstNewline + 1, lastFence).strip();
            }
        }
        return t;
    }
}
