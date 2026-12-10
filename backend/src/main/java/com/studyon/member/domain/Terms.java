package com.studyon.member.domain;

/**
 * 현재 약관 버전. 약관 내용을 바꾸면 이 값을 올리면, 기존 회원은 다음 로그인 때 다시 동의 화면을 보게 된다.
 * (frontend/src/pages/legal 의 시행일과 맞춘다)
 */
public final class Terms {

    public static final String CURRENT_VERSION = "2026-12-10";

    private Terms() {
    }
}
