package com.studyon.flashcard.domain;

/** 복습 평가: 다시(모름) / 어려움 / 알맞음 / 쉬움 → SM-2 의 품질 점수 0, 3, 4, 5 */
public enum ReviewGrade {
    AGAIN(0), HARD(3), GOOD(4), EASY(5);

    private final int quality;

    ReviewGrade(int quality) {
        this.quality = quality;
    }

    public int quality() {
        return quality;
    }
}
