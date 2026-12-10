package com.studyon.studylog.domain;

/**
 * 회원별 집중 시간 합계 (랭킹 집계용 JPQL 프로젝션)
 */
public record MemberRankingRow(Long memberId, String nickname, Long totalSeconds) {
}
