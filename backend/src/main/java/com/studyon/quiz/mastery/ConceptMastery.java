package com.studyon.quiz.mastery;


import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 개념별 숙련도 (지식 추적의 가벼운 버전, 스프링 없이 테스트 가능한 순수 함수).
 *
 * <p>문제 풀이·복습 카드 결과 하나하나를 "관찰"로 보고, 개념마다 맞힌 비율을 구하되
 * <ul>
 *   <li>최근 결과일수록 무겁게: 2주가 지날 때마다 무게가 절반 (잊어버림을 반영)</li>
 *   <li>맞음 0.5·틀림 0.5 를 미리 넣어서 한 번의 결과로 0%·100% 가 되지 않게 (최근에 세 번 연속 맞히면 숙련)</li>
 * </ul>
 * 숙련: 80% 이상이고 두 번 이상 확인됨 / 익히는 중: 60% 이상 / 약점: 그 아래.
 */
public final class ConceptMastery {

    static final double HALF_LIFE_DAYS = 14;
    static final double PRIOR = 0.5;

    private ConceptMastery() {
    }

    public enum Level { WEAK, LEARNING, MASTERED }

    public record Observation(String concept, boolean correct, LocalDateTime at) {
    }

    public record Mastery(String concept, int percent, Level level, int observations, int correct, LocalDateTime lastSeen) {
    }

    /** 약한 개념부터 (같으면 많이 본 개념 먼저) */
    public static List<Mastery> compute(List<Observation> observations, LocalDateTime now) {
        Map<String, List<Observation>> byKey = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> names = new HashMap<>();
        for (Observation o : observations) {
            if (o.concept() == null || o.concept().isBlank()) {
                continue;
            }
            String key = key(o.concept());
            byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(o);
            names.computeIfAbsent(key, k -> new HashMap<>()).merge(o.concept().strip(), 1, Integer::sum);
        }
        List<Mastery> result = new ArrayList<>();
        byKey.forEach((key, list) -> {
            double weighted = 0;
            double weights = 0;
            int correct = 0;
            LocalDateTime last = null;
            for (Observation o : list) {
                double days = Math.max(0, Duration.between(o.at(), now).toHours() / 24.0);
                double w = Math.pow(0.5, days / HALF_LIFE_DAYS);
                weights += w;
                if (o.correct()) {
                    weighted += w;
                    correct++;
                }
                if (last == null || o.at().isAfter(last)) {
                    last = o.at();
                }
            }
            int percent = (int) Math.round((weighted + PRIOR) / (weights + 2 * PRIOR) * 100);
            Level level = percent >= 80 && list.size() >= 2 ? Level.MASTERED : percent >= 60 ? Level.LEARNING : Level.WEAK;
            // 같은 개념을 여러 표기로 썼다면 가장 많이 쓴 표기로
            String name = names.get(key).entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
            result.add(new Mastery(name, percent, level, list.size(), correct, last));
        });
        result.sort(Comparator.comparingInt(Mastery::percent).thenComparing(Comparator.comparingInt(Mastery::observations).reversed()));
        return result;
    }

    /** 띄어쓰기·대소문자·괄호 차이는 같은 개념으로 */
    public static String key(String concept) {
        return concept.toLowerCase(Locale.ROOT).replaceAll("[\\s()（）\\[\\]·\\-_]", "");
    }
}
