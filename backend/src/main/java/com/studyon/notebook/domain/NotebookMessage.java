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

/** 노트북 채팅 한 줄. citations 는 인용한 조각 id 를 쉼표로 이어 저장 (예: "12,15") */
@Getter
@Entity
@Table(name = "notebook_messages")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotebookMessage {

    public static final String USER = "USER";
    public static final String ASSISTANT = "AI";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notebook_id", nullable = false)
    private Long notebookId;

    @Column(nullable = false, length = 10)
    private String role;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(columnDefinition = "TEXT")
    private String citations;

    @Column(name = "generated_by", length = 10)
    private String generatedBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** TUTOR: 답 대신 질문으로 이끈 튜터 모드 답변 (일반 답변은 null) */
    @Column(length = 10)
    private String mode;

    /** 오프라인 튜터가 낸 빈칸의 정답. 사용자에게 보내지 않고, 다음 답을 채점할 때만 쓴다 */
    @Column(name = "tutor_answer", length = 100)
    private String tutorAnswer;

    public NotebookMessage(Long notebookId, String role, String content, String citations, String generatedBy, LocalDateTime createdAt,
                           String mode, String tutorAnswer) {
        this(notebookId, role, content, citations, generatedBy, createdAt);
        this.mode = mode;
        this.tutorAnswer = tutorAnswer;
    }

    public NotebookMessage(Long notebookId, String role, String content, String citations, String generatedBy, LocalDateTime createdAt) {
        this.notebookId = notebookId;
        this.role = role;
        this.content = content;
        this.citations = citations;
        this.generatedBy = generatedBy;
        this.createdAt = createdAt;
    }
}
