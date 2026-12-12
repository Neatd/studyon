package com.studyon.flashcard.domain;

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

@Getter
@Entity
@Table(name = "flashcards")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Flashcard {

    /** 카드를 어떻게 만들었는지 */
    public static final String AI = "AI";
    public static final String OFFLINE = "OFFLINE";
    public static final String WRONG = "WRONG";     // 퀴즈에서 틀린 문제 (오답노트)
    public static final String MANUAL = "MANUAL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "notebook_id")
    private Long notebookId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String front;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String back;

    @Column(nullable = false, length = 10)
    private String origin;

    @Column(name = "source_question_id")
    private Long sourceQuestionId;

    @Column(name = "due_at", nullable = false)
    private LocalDateTime dueAt;

    @Column(name = "interval_days", nullable = false)
    private int intervalDays;

    @Column(nullable = false)
    private double ease;

    @Column(nullable = false)
    private int reps;

    @Column(nullable = false)
    private int lapses;

    @Column(name = "last_reviewed_at")
    private LocalDateTime lastReviewedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public Flashcard(Long memberId, Long notebookId, String front, String back, String origin, Long sourceQuestionId,
                     LocalDateTime now) {
        this.memberId = memberId;
        this.notebookId = notebookId;
        this.front = front;
        this.back = back;
        this.origin = origin;
        this.sourceQuestionId = sourceQuestionId;
        this.dueAt = now; // 새 카드는 바로 복습 대상
        this.intervalDays = 0;
        this.ease = Sm2.INITIAL_EASE;
        this.reps = 0;
        this.lapses = 0;
        this.createdAt = now;
    }

    public void review(ReviewGrade grade, LocalDateTime now) {
        Sm2.State next = Sm2.next(new Sm2.State(intervalDays, ease, reps, lapses, dueAt), grade, now);
        this.intervalDays = next.intervalDays();
        this.ease = next.ease();
        this.reps = next.reps();
        this.lapses = next.lapses();
        this.dueAt = next.dueAt();
        this.lastReviewedAt = now;
    }

    /** 같은 문제를 또 틀렸다: 다시 바로 복습하도록 */
    public void relapse(LocalDateTime now) {
        review(ReviewGrade.AGAIN, now);
        this.dueAt = now;
    }

    public void edit(String front, String back) {
        this.front = front;
        this.back = back;
    }
}
