package com.studyon.quiz.service;

import com.studyon.quiz.domain.QuestionType;

import java.util.List;

/** 검증을 통과한 문제 (sourceNumber: 프롬프트에 넣은 근거 조각 번호, 없으면 0) */
public record GeneratedQuestion(QuestionType type, String question, List<String> choices, String answer,
                                String explanation, int sourceNumber) {
}
