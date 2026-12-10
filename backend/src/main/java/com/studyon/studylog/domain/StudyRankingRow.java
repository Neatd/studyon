package com.studyon.studylog.domain;

/**
 * 스터디별 집중 시간 합계 (랭킹 집계용 JPQL 프로젝션)
 */
public record StudyRankingRow(Long studyId, String studyName, Long totalSeconds) {
}
