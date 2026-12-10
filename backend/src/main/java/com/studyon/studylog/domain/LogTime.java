package com.studyon.studylog.domain;

import java.time.LocalDateTime;

/**
 * 학습 기록에서 시작 시각과 집중 시간만 가져오는 JPQL 프로젝션 (잔디 캘린더/연속일 계산용)
 */
public record LogTime(LocalDateTime startedAt, Integer focusSeconds) {
}
