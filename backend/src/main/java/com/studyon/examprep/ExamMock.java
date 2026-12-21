package com.studyon.examprep;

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

/** 시험의 모의고사 한 회 (문제집은 quiz 모듈의 것을 그대로 쓴다) */
@Getter
@Entity
@Table(name = "exam_mocks")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExamMock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "quiz_id", nullable = false)
    private Long quizId;

    @Column(name = "round_no", nullable = false)
    private int round;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public ExamMock(Long examId, Long quizId, int round, LocalDateTime createdAt) {
        this.examId = examId;
        this.quizId = quizId;
        this.round = round;
        this.createdAt = createdAt;
    }
}
