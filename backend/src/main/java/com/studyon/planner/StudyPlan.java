package com.studyon.planner;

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

/** 회원의 최근 학습 계획 (회원마다 하나) */
@Getter
@Entity
@Table(name = "study_plans")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudyPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false, unique = true)
    private Long memberId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "generated_by", nullable = false, length = 10)
    private String generatedBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public StudyPlan(Long memberId, String content, String generatedBy, LocalDateTime createdAt) {
        this.memberId = memberId;
        replace(content, generatedBy, createdAt);
    }

    public void replace(String content, String generatedBy, LocalDateTime createdAt) {
        this.content = content;
        this.generatedBy = generatedBy;
        this.createdAt = createdAt;
    }
}
