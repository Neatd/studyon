package com.studyon.game;

/**
 * 경험치(XP)와 레벨 — 저장하지 않고 이미 있는 기록에서 계산한다 (기록이 곧 근거, 따로 맞출 장부가 없다).
 * <ul>
 *   <li>집중 1분 = 1 XP</li>
 *   <li>문제집 한 번 풀기 = 5 XP + 맞힌 문제 수</li>
 *   <li>복습 카드 1장 = 1 XP</li>
 * </ul>
 * 레벨 L 에 필요한 누적 XP = 50 × L × (L − 1) → 2레벨 100, 3레벨 300, 5레벨 1,000, 10레벨 4,500.
 * 하루 1시간이면 열흘쯤 5레벨, 두세 달이면 10레벨: 초반엔 자주 오르고 갈수록 천천히.
 */
public final class Xp {

    public static final int PER_QUIZ = 5;

    private Xp() {
    }

    public record Activity(long focusSeconds, long quizzes, long correctAnswers, long reviews) {
        public static final Activity NONE = new Activity(0, 0, 0, 0);

        public Activity plus(Activity o) {
            return new Activity(focusSeconds + o.focusSeconds, quizzes + o.quizzes, correctAnswers + o.correctAnswers, reviews + o.reviews);
        }
    }

    public record Level(int level, String title, long totalXp, long levelStartXp, long nextLevelXp) {
        /** 다음 레벨까지 진행률 0~100 */
        public int progressPercent() {
            long span = nextLevelXp - levelStartXp;
            return span <= 0 ? 100 : (int) Math.min(100, (totalXp - levelStartXp) * 100 / span);
        }
    }

    public static long of(Activity a) {
        return a.focusSeconds() / 60 + a.quizzes() * PER_QUIZ + a.correctAnswers() + a.reviews();
    }

    public static long xpForLevel(int level) {
        return 50L * level * (level - 1);
    }

    public static Level level(long totalXp) {
        int level = 1;
        while (xpForLevel(level + 1) <= totalXp && level < 999) {
            level++;
        }
        return new Level(level, title(level), totalXp, xpForLevel(level), xpForLevel(level + 1));
    }

    static String title(int level) {
        if (level >= 30) {
            return "공부 마스터";
        }
        if (level >= 20) {
            return "공부벌레";
        }
        if (level >= 10) {
            return "집중러";
        }
        if (level >= 5) {
            return "꾸준이";
        }
        return "새싹";
    }
}
