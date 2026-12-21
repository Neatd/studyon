package com.studyon.quiz.service;

import com.studyon.quiz.domain.QuestionType;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 오답 원인 분석을 DB 한 칸(TEXT)에 저장하는 형식: 줄마다 "이름\t값", 값 안의 줄바꿈은 \n 으로.
 * (JSON 라이브러리 없이 읽고 쓰기 쉽게 — 마인드맵·계획과 같은 방식)
 */
public final class FeedbackCodec {

    private static final char CHOICE_SEP = '\u001F';

    private FeedbackCodec() {
    }

    public record Practice(QuestionType type, String question, List<String> choices, String answer, String explanation) {
    }

    public record Feedback(String diagnosis, String explanation, String tip, Practice practice, String generatedBy) {
    }

    public static String write(Feedback f) {
        StringBuilder sb = new StringBuilder();
        line(sb, "by", f.generatedBy());
        line(sb, "diagnosis", f.diagnosis());
        line(sb, "explanation", f.explanation());
        line(sb, "tip", f.tip());
        if (f.practice() != null) {
            Practice p = f.practice();
            line(sb, "ptype", p.type().name());
            line(sb, "pq", p.question());
            line(sb, "pc", String.join(String.valueOf(CHOICE_SEP), p.choices()));
            line(sb, "pa", p.answer());
            line(sb, "pe", p.explanation());
        }
        return sb.toString();
    }

    public static Optional<Feedback> read(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        Map<String, String> v = new HashMap<>();
        for (String line : text.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab > 0) {
                v.put(line.substring(0, tab), unescape(line.substring(tab + 1)));
            }
        }
        if (!v.containsKey("diagnosis")) {
            return Optional.empty();
        }
        Practice practice = null;
        if (v.containsKey("ptype") && v.containsKey("pq") && v.containsKey("pa")) {
            try {
                String choices = v.getOrDefault("pc", "");
                practice = new Practice(QuestionType.valueOf(v.get("ptype")), v.get("pq"),
                        choices.isEmpty() ? List.of() : Arrays.asList(choices.split(String.valueOf(CHOICE_SEP))),
                        v.get("pa"), emptyToNull(v.get("pe")));
            } catch (IllegalArgumentException e) {
                practice = null;
            }
        }
        return Optional.of(new Feedback(v.get("diagnosis"), emptyToNull(v.get("explanation")), emptyToNull(v.get("tip")),
                practice, v.getOrDefault("by", "OFFLINE")));
    }

    private static void line(StringBuilder sb, String name, String value) {
        sb.append(name).append('\t').append(escape(value == null ? "" : value)).append('\n');
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", " ").replace("\r", "");
    }

    private static String unescape(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                out.append(n == 'n' ? '\n' : n);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String emptyToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
