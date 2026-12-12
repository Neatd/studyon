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

/** 자료를 1,000자 안팎으로 나눈 조각. 검색과 인용(어느 자료 몇 쪽)의 단위 */
@Getter
@Entity
@Table(name = "source_chunks")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SourceChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_id", nullable = false)
    private Long sourceId;

    @Column(name = "notebook_id", nullable = false)
    private Long notebookId;

    @Column(nullable = false)
    private int seq;

    @Column(name = "page_from", nullable = false)
    private int pageFrom;

    @Column(name = "page_to", nullable = false)
    private int pageTo;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    public SourceChunk(Long sourceId, Long notebookId, int seq, int pageFrom, int pageTo, String content) {
        this.sourceId = sourceId;
        this.notebookId = notebookId;
        this.seq = seq;
        this.pageFrom = pageFrom;
        this.pageTo = pageTo;
        this.content = content;
    }

    /** 인용 표시용 쪽 번호 ("p.3" / "p.3-4"). 붙여 넣은 텍스트는 0 */
    public String pageLabel() {
        if (pageFrom <= 0) {
            return "";
        }
        return pageFrom == pageTo ? "p." + pageFrom : "p." + pageFrom + "-" + pageTo;
    }
}
