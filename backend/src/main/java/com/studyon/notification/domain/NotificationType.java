package com.studyon.notification.domain;

public enum NotificationType {
    STUDY_JOINED,   // 내 스터디에 누군가 가입
    NEW_POST,       // 가입한 스터디에 새 글
    GOAL_ACHIEVED,  // 오늘 목표 달성
    STREAK,         // 연속 학습일 기록 (3, 7, 14, 30, 50, 100일)
    QUIZ_SHARED,    // 가입한 스터디에 문제집 공유
    BADGE,          // 새 배지
    CHALLENGE,      // 가입한 스터디에 새 챌린지
    WEEKLY_REPORT,  // 월요일 아침 지난주 학습 리포트
    SYSTEM_ALERT,   // 운영자: 장애 알림
    TOGETHER,       // 가입한 스터디에서 함께 집중 시작
    SECURITY        // 내 계정: 새 기기 로그인, 2단계 인증 변경, 토큰 재사용 감지
}
