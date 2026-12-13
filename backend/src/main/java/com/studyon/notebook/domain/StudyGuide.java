package com.studyon.notebook.domain;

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

/**
 * 학습 가이드: 요약 · 핵심 정리 · 용어 · 생각해 볼 질문.
 * 목록 항목은 줄마다 하나씩, 용어는 "용어\t뜻" 으로 저장한다.
 */
@Getter
@Entity
@Table(name = "study_guides")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudyGuide {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notebook_id", nullable = false)
    private Long notebookId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String summary;

    @Column(name = "key_points", nullable = false, columnDefinition = "TEXT")
    private String keyPoints;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String terms;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String questions;

    /** 마인드맵 ("깊이\t주제" 줄 목록, MindMap.serialize) */
    @Column(name = "mind_map", columnDefinition = "TEXT")
    private String mindMap;

    @Column(name = "generated_by", nullable = false, length = 10)
    private String generatedBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public StudyGuide(Long notebookId, String summary, String keyPoints, String terms, String questions, String mindMap,
                      String generatedBy, LocalDateTime createdAt) {
        this.mindMap = mindMap;
        this.notebookId = notebookId;
        this.summary = summary;
        this.keyPoints = keyPoints;
        this.terms = terms;
        this.questions = questions;
        this.generatedBy = generatedBy;
        this.createdAt = createdAt;
    }
}
