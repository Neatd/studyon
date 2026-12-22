package com.studyon.notification.service;

import java.util.Set;

/**
 * 다른 도메인이 발행하고 알림 모듈이 구독하는 이벤트.
 * 스터디/게시글/학습 기록 서비스는 알림 테이블을 모른다 → 알림 방식(앱 안, 메일, 푸시)을 바꿔도 그쪽 코드는 그대로.
 */
public final class NotificationEvents {

    private NotificationEvents() {
    }

    public record StudyJoined(Long studyId, String studyName, Long leaderId, String joinerNickname) {
    }

    public record PostCreated(Long studyId, String studyName, Long postId, Long authorId, String authorNickname, String title) {
    }

    public record QuizShared(Long studyId, String studyName, Long quizId, String quizTitle, int questionCount,
                             Long sharerId, String sharerNickname) {
    }

    public record BadgeEarned(Long memberId, String emoji, String name, String description) {
    }

    public record ChallengeStarted(Long studyId, String studyName, Long creatorId, String creatorNickname, String title,
                                   String goal, int days) {
    }

    /** 계정 보안 알림: 앱 안 알림 + (실제 이메일이 있는 계정이면) 메일. link 는 보안 설정 */
    public record SecurityNotice(Long memberId, String email, String title, String body) {
    }

    public record SystemAlert(Long memberId, String title, String body) {
    }

    public record WeeklyReportReady(Long memberId, String title, String body) {
    }

    /** alreadyHere: 이미 방에 들어와 있는 사람 (알림 불필요) */
    public record TogetherStarted(Long studyId, String studyName, Long hostId, String hostNickname, int focusMinutes,
                                  int rounds, Set<Long> alreadyHere) {
    }

    public record GoalAchieved(Long memberId, int goalMinutes, int streakDays) {
    }
}
