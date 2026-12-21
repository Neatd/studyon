package com.studyon.game;

/** 회원별 집계 (문제집 풀이 수·맞힌 수, 복습 카드 수) */
public interface MemberCount {
    Long getMemberId();

    Long getTotal();

    Long getAmount();
}
