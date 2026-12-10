package com.studyon.member.domain;

/**
 * 관심사 / 스터디 카테고리
 * 한글 라벨을 서버가 함께 내려줘서 프론트에 매핑 코드를 중복으로 두지 않는다.
 * (기존 프론트는 같은 삼항연산자 매핑을 페이지마다 복사해두었음)
 */
public enum Category {
    IT_PROGRAMMING("개발/프로그래밍"),
    IT("IT"),
    GAME_DEV("게임 개발"),
    CREATIVE("크리에이티브"),
    ACADEMICS("학문/외국어"),
    CAREER("커리어"),
    LIFE("자기계발");

    private final String label;

    Category(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
