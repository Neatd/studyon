package com.studyon.quiz.domain;

public enum QuestionType {
    MULTIPLE_CHOICE, // 4지선다
    TRUE_FALSE,      // O / X
    SHORT_ANSWER     // 단답형 (여러 표현을 | 로 구분해 저장)
}
