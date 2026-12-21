package com.studyon.quiz.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "quiz_attempt_answers")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuizAttemptAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "attempt_id", nullable = false)
    private Long attemptId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(length = 500)
    private String answer;

    @Column(nullable = false)
    private boolean correct;

    /** 오답 원인 분석 결과 (FeedbackCodec 형식, 한 번 만들면 다시 쓰기) */
    @Column(columnDefinition = "TEXT")
    private String feedback;

    public QuizAttemptAnswer(Long attemptId, Long questionId, String answer, boolean correct) {
        this.attemptId = attemptId;
        this.questionId = questionId;
        this.answer = answer;
        this.correct = correct;
    }

    public void saveFeedback(String encoded) {
        this.feedback = encoded;
    }
}
