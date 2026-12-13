package com.studyon.studylog.domain;

/**
 * 프론트의 자세 판정 결과 종류 (frontend/src/features/posture/postureRules.ts 의 PostureIssue 와 동일)
 */
public enum PostureIssue {
    SHOULDER_TILT("어깨 기울어짐"),
    HEAD_TILT("고개 기울어짐"),
    HEAD_SIDE("고개 치우침"),
    HEAD_DOWN("거북목·고개 숙임"),
    FORWARD_HEAD("머리 앞으로 내밂"),
    TOO_CLOSE("화면에 너무 가까움"),
    SLOUCH("구부정한 자세");

    private final String label;

    PostureIssue(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
