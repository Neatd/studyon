package com.studyon.studylog.domain;

/** 랭킹 1단계 집계 결과: 회원/스터디 id 와 기간 내 집중 시간 합계 */
public record RankingTotal(Long id, Long totalSeconds) {
}
