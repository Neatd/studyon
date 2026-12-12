package com.studyon.notebook.domain;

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

/** 노트북에 올린 자료 하나. 원본 파일은 저장하지 않고 추출한 텍스트 조각만 SourceChunk 로 보관한다 */
@Getter
@Entity
@Table(name = "notebook_sources")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotebookSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notebook_id", nullable = false)
    private Long notebookId;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private SourceType type;

    @Column(name = "page_count", nullable = false)
    private int pageCount;

    @Column(name = "char_count", nullable = false)
    private int charCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Extraction extraction;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public NotebookSource(Long notebookId, String title, SourceType type, int pageCount, int charCount,
                          Extraction extraction, LocalDateTime createdAt) {
        this.notebookId = notebookId;
        this.title = title;
        this.type = type;
        this.pageCount = pageCount;
        this.charCount = charCount;
        this.extraction = extraction;
        this.createdAt = createdAt;
    }
}
