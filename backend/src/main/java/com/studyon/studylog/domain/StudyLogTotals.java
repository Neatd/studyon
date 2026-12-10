package com.studyon.studylog.domain;

/**
 * 기간 내 학습 합계 (JPQL 프로젝션)
 */
public record StudyLogTotals(Long focusSeconds, Long postureWarnings, Long sessions) {
}
