package com.studyon.game;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 스터디 챌린지: start~end 동안 각자 target 만큼 채우기 */
@Getter
@Entity
@Table(name = "study_challenges")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudyChallenge {

    /** 무엇으로 셀지 */
    public enum Metric {
        FOCUS_MINUTES("집중", "분"), QUIZZES("문제집 풀기", "회"), CARDS("복습 카드", "장"), XP("경험치", "XP");

        private final String label;
        private final String unit;

        Metric(String label, String unit) {
            this.label = label;
            this.unit = unit;
        }

        public String label() {
            return label;
        }

        public String unit() {
            return unit;
        }

        public long valueOf(Xp.Activity a) {
            return switch (this) {
                case FOCUS_MINUTES -> a.focusSeconds() / 60;
                case QUIZZES -> a.quizzes();
                case CARDS -> a.reviews();
                case XP -> Xp.of(a);
            };
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "study_id", nullable = false)
    private Long studyId;

    @Column(name = "creator_id", nullable = false)
    private Long creatorId;

    @Column(nullable = false, length = 60)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Metric metric;

    @Column(nullable = false)
    private int target;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public StudyChallenge(Long studyId, Long creatorId, String title, Metric metric, int target, LocalDate startDate,
                          LocalDate endDate, LocalDateTime createdAt) {
        this.studyId = studyId;
        this.creatorId = creatorId;
        this.title = title;
        this.metric = metric;
        this.target = target;
        this.startDate = startDate;
        this.endDate = endDate;
        this.createdAt = createdAt;
    }
}
