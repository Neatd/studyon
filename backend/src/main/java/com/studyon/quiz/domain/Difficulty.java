package com.studyon.quiz.domain;

public enum Difficulty {
    EASY("기본 개념과 정의를 그대로 묻는 쉬운 문제"),
    NORMAL("개념을 이해했는지 확인하는, 자격증 필기 수준의 문제"),
    HARD("여러 개념을 비교·적용해야 하고 헷갈리는 오답 보기가 있는 어려운 문제");

    private final String description;

    Difficulty(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
