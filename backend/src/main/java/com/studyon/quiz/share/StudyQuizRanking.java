package com.studyon.quiz.share;


import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 함께 푼 문제집의 순위 계산 (스프링 없이 테스트할 수 있게 순수 함수로 분리).
 * - 순위는 "첫 도전" 점수로 매긴다: 다시 풀면 점수가 오르는 건 당연하니, 처음 실력으로 공정하게 비교.
 * - 최고 점수와 도전 횟수는 함께 보여줘서 "다시 풀어서 만점" 같은 노력도 보이게.
 * - 같은 점수면 같은 등수(1, 1, 3 …), 표시 순서는 먼저 푼 사람이 위.
 */
public final class StudyQuizRanking {

    private StudyQuizRanking() {
    }

    /** 한 번의 풀이 (id 오름차순 = 시간 순으로 넘겨야 한다) */
    public record Attempt(Long id, Long memberId, int score, int total, LocalDateTime at) {
    }

    public record Entry(int rank, Long memberId, int firstPercent, int bestPercent, int attempts, LocalDateTime firstAt) {
    }

    public static List<Entry> rank(List<Attempt> attemptsInOrder) {
        Map<Long, List<Attempt>> byMember = new LinkedHashMap<>();
        for (Attempt a : attemptsInOrder) {
            byMember.computeIfAbsent(a.memberId(), k -> new ArrayList<>()).add(a);
        }
        List<Entry> unranked = new ArrayList<>();
        byMember.forEach((memberId, list) -> {
            Attempt first = list.getFirst();
            int best = list.stream().mapToInt(a -> percent(a.score(), a.total())).max().orElse(0);
            unranked.add(new Entry(0, memberId, percent(first.score(), first.total()), best, list.size(), first.at()));
        });
        unranked.sort(Comparator.comparingInt(Entry::firstPercent).reversed().thenComparing(Entry::firstAt));
        List<Entry> ranked = new ArrayList<>();
        for (int i = 0; i < unranked.size(); i++) {
            Entry e = unranked.get(i);
            int rank = i > 0 && ranked.get(i - 1).firstPercent() == e.firstPercent() ? ranked.get(i - 1).rank() : i + 1;
            ranked.add(new Entry(rank, e.memberId(), e.firstPercent(), e.bestPercent(), e.attempts(), e.firstAt()));
        }
        return ranked;
    }

    /** 각 멤버의 첫 풀이 id (문제별 정답률은 첫 풀이로만 센다) */
    public static List<Long> firstAttemptIds(List<Attempt> attemptsInOrder) {
        Map<Long, Long> first = new LinkedHashMap<>();
        for (Attempt a : attemptsInOrder) {
            first.putIfAbsent(a.memberId(), a.id());
        }
        return List.copyOf(first.values());
    }

    public static int percent(int score, int total) {
        return total == 0 ? 0 : Math.round(score * 100f / total);
    }
}
