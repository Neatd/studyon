package com.studyon.notebook.domain;

import com.studyon.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** AI 노트북: 한 과목/시험 단위로 자료를 모아두는 공간 (본인만 볼 수 있음) */
@Getter
@Entity
@Table(name = "notebooks")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notebook extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, length = 8)
    private String emoji;

    public Notebook(Long memberId, String title, String emoji) {
        this.memberId = memberId;
        this.title = title;
        this.emoji = emoji;
    }

    public void rename(String title, String emoji) {
        this.title = title;
        this.emoji = emoji;
    }

    public boolean isOwner(Long memberId) {
        return this.memberId.equals(memberId);
    }
}
