package com.studyon.quiz.service;

import com.studyon.quiz.domain.QuestionType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * AI 가 만든 문제를 검증한다 (가드레일). 하나라도 이상한 문제는 버리고, 정상 문제만 돌려준다.
 * - 객관식: 보기 3~5개, 서로 다름, 정답이 보기 중 하나 (보기 번호·알파벳으로 답해도 보기 문장으로 바꿈)
 * - OX: 정답을 O / X 로 통일 (참/거짓, true/false 등)
 * - 단답형: 정답 50자 이하
 * - 근거 조각 번호가 실제로 준 범위 안인지, 같은 문제가 중복되지 않는지
 */
public final class QuizParser {

    static final int MAX_QUESTION = 500;
    static final int MAX_CHOICE = 150;
    static final int MAX_SHORT_ANSWER = 50;
    static final int MAX_EXPLANATION = 800;
    static final int MAX_CONCEPT = 30;

    private QuizParser() {
    }

    public static List<GeneratedQuestion> parse(Map<?, ?> root, int sourceCount, int maxQuestions, Set<QuestionType> allowed) {
        List<GeneratedQuestion> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (!(root.get("questions") instanceof List<?> list)) {
            return out;
        }
        for (Object o : list) {
            if (out.size() >= maxQuestions) {
                break;
            }
            if (!(o instanceof Map<?, ?> q)) {
                continue;
            }
            GeneratedQuestion parsed = parseOne(q, sourceCount);
            if (parsed != null && allowed.contains(parsed.type()) && seen.add(normalize(parsed.question()))) {
                out.add(parsed);
            }
        }
        return out;
    }

    public static GeneratedQuestion parseOne(Map<?, ?> q, int sourceCount) {
        QuestionType type = typeOf(text(q.get("type")));
        String question = text(q.get("question"));
        String answer = text(q.get("answer"));
        if (type == null || question == null || answer == null || question.length() < 5 || question.length() > MAX_QUESTION) {
            return null;
        }
        String explanation = text(q.get("explanation"));
        if (explanation != null && explanation.length() > MAX_EXPLANATION) {
            explanation = explanation.substring(0, MAX_EXPLANATION);
        }
        int source = q.get("source") instanceof Number n ? n.intValue() : 0;
        if (source < 1 || source > sourceCount) {
            source = 0;
        }
        String concept = concept(text(q.get("concept")));

        switch (type) {
            case MULTIPLE_CHOICE -> {
                List<String> choices = choices(q.get("choices"));
                if (choices == null) {
                    return null;
                }
                String matched = matchChoice(answer, choices);
                if (matched == null) {
                    return null;
                }
                return new GeneratedQuestion(type, question, choices, matched, explanation, source, concept);
            }
            case TRUE_FALSE -> {
                String ox = toOx(answer);
                return ox == null ? null : new GeneratedQuestion(type, question, List.of("O", "X"), ox, explanation, source, concept);
            }
            case SHORT_ANSWER -> {
                if (answer.length() > MAX_SHORT_ANSWER) {
                    return null;
                }
                return new GeneratedQuestion(type, question, List.of(), answer, explanation, source, concept);
            }
            default -> {
                return null;
            }
        }
    }

    /** 개념 이름: 30자 안, 문장 부호로 끝나는 문장형은 받지 않는다 */
    public static String concept(String raw) {
        if (raw == null) {
            return null;
        }
        String c = raw.replaceAll("\\s+", " ").strip();
        if (c.isEmpty() || c.length() > MAX_CONCEPT || c.endsWith(".") || c.endsWith("?")) {
            return null;
        }
        return c;
    }

    private static List<String> choices(Object raw) {
        if (!(raw instanceof List<?> list) || list.size() < 3 || list.size() > 5) {
            return null;
        }
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        Set<String> normalized = new HashSet<>();
        for (Object o : list) {
            String c = text(o);
            if (c == null || c.length() > MAX_CHOICE) {
                return null;
            }
            c = stripChoicePrefix(c);
            if (!normalized.add(normalize(c))) {
                return null; // 같은 보기 두 번
            }
            unique.add(c);
        }
        return List.copyOf(unique);
    }

    /** 정답이 보기 문장 / 보기 번호(1~5) / 알파벳(A~E) / ①~⑤ 중 무엇으로 와도 보기 문장으로 */
    static String matchChoice(String answer, List<String> choices) {
        String a = stripChoicePrefix(answer);
        for (String c : choices) {
            if (normalize(c).equals(normalize(a))) {
                return c;
            }
        }
        String t = answer.strip().toUpperCase(Locale.ROOT).replaceAll("[).\\s번]", "");
        int index = switch (t) {
            case "1", "A", "①" -> 0;
            case "2", "B", "②" -> 1;
            case "3", "C", "③" -> 2;
            case "4", "D", "④" -> 3;
            case "5", "E", "⑤" -> 4;
            default -> -1;
        };
        return index >= 0 && index < choices.size() ? choices.get(index) : null;
    }

    static String toOx(String answer) {
        String a = answer.strip().toLowerCase(Locale.ROOT);
        if (Set.of("o", "○", "true", "참", "맞다", "맞음", "예", "yes").contains(a)) {
            return "O";
        }
        if (Set.of("x", "×", "false", "거짓", "틀리다", "틀림", "아니오", "no").contains(a)) {
            return "X";
        }
        return null;
    }

    private static QuestionType typeOf(String raw) {
        if (raw == null) {
            return null;
        }
        return switch (raw.strip().toUpperCase(Locale.ROOT)) {
            case "MULTIPLE_CHOICE", "MCQ", "객관식" -> QuestionType.MULTIPLE_CHOICE;
            case "TRUE_FALSE", "OX", "O/X" -> QuestionType.TRUE_FALSE;
            case "SHORT_ANSWER", "SHORT", "단답형" -> QuestionType.SHORT_ANSWER;
            default -> null;
        };
    }

    /** "1) 보기", "A. 보기", "① 보기" 앞의 번호 표시를 뗀다 */
    static String stripChoicePrefix(String choice) {
        return choice.strip().replaceFirst("^(?:[1-5][).]|[A-Ea-e][).]|[①②③④⑤])\\s*", "").strip();
    }

    static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Punct}·“”‘’「」]", "");
    }

    private static String text(Object o) {
        if (o instanceof String s && !s.isBlank()) {
            return s.strip();
        }
        if (o instanceof Number n) {
            return n.toString();
        }
        if (o instanceof Boolean b) {
            return b ? "O" : "X";
        }
        return null;
    }
}
