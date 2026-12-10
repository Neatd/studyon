package com.studyon.study.service;

import com.studyon.member.domain.Category;
import com.studyon.study.domain.Study;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 스터디 추천 점수 계산 (DB 와 분리된 순수 로직이라 단위 테스트가 쉽다)
 * - 관심 분야 일치: +100
 * - 최근 7일 스터디원 집중 시간: 1시간당 +5 (최대 +50) → "같이 공부하는 사람이 있는" 스터디 우선
 * - 함께하는 사람 2명 이상: +10, 자리가 거의 찬 스터디(남은 자리 1~2): +5 (사회적 증거)
 */
public final class StudyRecommender {

    private StudyRecommender() {
    }

    public record Scored(Study study, int score, List<String> reasons) {
    }

    public static List<Scored> rank(List<Study> candidates, Set<Category> interests,
                                    Map<Long, Long> recentFocusSeconds, int limit) {
        return candidates.stream()
                .map(s -> score(s, interests, recentFocusSeconds.getOrDefault(s.getId(), 0L)))
                .sorted(Comparator.comparingInt(Scored::score).reversed()
                        .thenComparing(sc -> sc.study().getId(), Comparator.reverseOrder()))
                .limit(limit)
                .toList();
    }

    static Scored score(Study study, Set<Category> interests, long recentFocusSeconds) {
        int score = 0;
        List<String> reasons = new ArrayList<>();
        if (interests.contains(study.getCategory())) {
            score += 100;
            reasons.add("관심 분야 · " + study.getCategory().label());
        }
        long hours = recentFocusSeconds / 3600;
        if (hours > 0) {
            score += (int) Math.min(50, hours * 5);
            reasons.add("이번 주 " + hours + "시간 함께 공부");
        }
        if (study.getMemberCount() >= 2) {
            score += 10;
        }
        int left = study.getMaxMembers() - study.getMemberCount();
        if (left > 0 && left <= 2) {
            score += 5;
            reasons.add("자리 " + left + "개 남음");
        }
        return new Scored(study, score, List.copyOf(reasons));
    }
}
