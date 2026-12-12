package com.studyon.flashcard.domain;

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

import java.time.LocalDateTime;

/** 복습 기록 (오늘 몇 장 복습했는지, 정답률 통계) */
@Getter
@Entity
@Table(name = "flashcard_reviews")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FlashcardReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "card_id", nullable = false)
    private Long cardId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ReviewGrade grade;

    @Column(name = "reviewed_at", nullable = false)
    private LocalDateTime reviewedAt;

    public FlashcardReview(Long cardId, Long memberId, ReviewGrade grade, LocalDateTime reviewedAt) {
        this.cardId = cardId;
        this.memberId = memberId;
        this.grade = grade;
        this.reviewedAt = reviewedAt;
    }
}
