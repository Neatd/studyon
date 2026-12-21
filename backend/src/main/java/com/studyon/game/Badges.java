package com.studyon.game;

import java.util.List;

/**
 * 배지 규칙. 기록에서 계산한 통계(Stats)만 보고 판단하는 순수 함수.
 * 아직 못 받은 배지는 진행 상황(현재/목표)을 함께 보여줘 다음 목표가 되게 한다.
 */
public final class Badges {

    private Badges() {
    }

    public record Stats(long focusMinutes, int longestStreak, long quizzes, boolean perfectQuiz, long reviews,
                        boolean nightOwl, boolean earlyBird, long studies, long tutorChats) {
    }

    public record Badge(String code, String emoji, String name, String description, boolean earned, long progress, long target) {
    }

    private record Rule(String code, String emoji, String name, String description, long target, java.util.function.ToLongFunction<Stats> value) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("FIRST_FOCUS", "🌱", "첫 집중", "처음으로 집중 기록을 남겼어요", 1, Stats::focusMinutes),
            new Rule("FOCUS_10H", "⏱️", "10시간", "집중 시간 누적 10시간", 600, Stats::focusMinutes),
            new Rule("FOCUS_100H", "🏔️", "100시간", "집중 시간 누적 100시간", 6000, Stats::focusMinutes),
            new Rule("STREAK_7", "🔥", "일주일 연속", "7일 연속 공부", 7, Stats::longestStreak),
            new Rule("STREAK_30", "🌋", "한 달 연속", "30일 연속 공부", 30, Stats::longestStreak),
            new Rule("QUIZ_10", "📝", "문제 풀이 10회", "문제집을 10번 풀었어요", 10, Stats::quizzes),
            new Rule("PERFECT", "💯", "만점", "5문제 이상 문제집을 만점", 1, s -> s.perfectQuiz() ? 1 : 0),
            new Rule("CARDS_100", "🃏", "복습 100장", "복습 카드 100장", 100, Stats::reviews),
            new Rule("NIGHT_OWL", "🦉", "올빼미", "자정~새벽 4시에 집중", 1, s -> s.nightOwl() ? 1 : 0),
            new Rule("EARLY_BIRD", "🌅", "아침형", "새벽 5~7시에 집중", 1, s -> s.earlyBird() ? 1 : 0),
            new Rule("TOGETHER", "🤝", "함께 공부", "스터디에 가입했어요", 1, Stats::studies),
            new Rule("TUTOR", "🎓", "튜터와 대화", "튜터 모드로 공부했어요", 1, Stats::tutorChats));

    public static List<Badge> evaluate(Stats stats) {
        return RULES.stream().map(r -> {
            long value = r.value().applyAsLong(stats);
            return new Badge(r.code(), r.emoji(), r.name(), r.description(), value >= r.target(), Math.min(value, r.target()), r.target());
        }).toList();
    }
}
