package com.studyon.quiz.domain;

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

/** 노트북 자료로 만든 문제집 */
@Getter
@Entity
@Table(name = "quizzes")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Quiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notebook_id", nullable = false)
    private Long notebookId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 100)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Difficulty difficulty;

    @Column(name = "question_count", nullable = false)
    private int questionCount;

    @Column(name = "generated_by", nullable = false, length = 10)
    private String generatedBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public Quiz(Long notebookId, Long memberId, String title, Difficulty difficulty, int questionCount,
                String generatedBy, LocalDateTime createdAt) {
        this.notebookId = notebookId;
        this.memberId = memberId;
        this.title = title;
        this.difficulty = difficulty;
        this.questionCount = questionCount;
        this.generatedBy = generatedBy;
        this.createdAt = createdAt;
    }
}
