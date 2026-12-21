package com.studyon.subject.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 시험 일정 (홈 화면 D-day 카드) */
@Getter
@Entity
@Table(name = "exams")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Exam {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 50)
    private String title;

    @Column(name = "exam_date", nullable = false)
    private LocalDate examDate;

    @Column(name = "subject_id")
    private Long subjectId;

    /** 시험 범위가 되는 AI 노트북 (시험 대비 모드) */
    @Column(name = "notebook_id")
    private Long notebookId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Exam(Long memberId, String title, LocalDate examDate, Long subjectId) {
        this.memberId = memberId;
        this.title = title;
        this.examDate = examDate;
        this.subjectId = subjectId;
    }

    public void linkNotebook(Long notebookId) {
        this.notebookId = notebookId;
    }
}
