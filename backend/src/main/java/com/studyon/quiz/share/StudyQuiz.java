package com.studyon.quiz.share;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 스터디에 공유한 문제집 */
@Getter
@Entity
@Table(name = "study_quizzes")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudyQuiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "study_id", nullable = false)
    private Long studyId;

    @Column(name = "quiz_id", nullable = false)
    private Long quizId;

    @Column(name = "shared_by", nullable = false)
    private Long sharedBy;

    @Column(length = 200)
    private String message;

    @Column(name = "shared_at", nullable = false)
    private LocalDateTime sharedAt;

    public StudyQuiz(Long studyId, Long quizId, Long sharedBy, String message, LocalDateTime sharedAt) {
        this.studyId = studyId;
        this.quizId = quizId;
        this.sharedBy = sharedBy;
        this.message = message;
        this.sharedAt = sharedAt;
    }
}
