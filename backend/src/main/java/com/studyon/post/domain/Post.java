package com.studyon.post.domain;

import com.studyon.global.common.BaseTimeEntity;
import com.studyon.member.domain.Member;
import com.studyon.study.domain.Study;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "posts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Post extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "study_id", nullable = false)
    private Study study;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private Member author;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** 신고 누적 또는 운영자 조치로 숨김 (작성자 본인만 볼 수 있음) */
    @Column(nullable = false)
    private boolean hidden;

    public Post(Study study, Member author, String title, String content) {
        this.study = study;
        this.author = author;
        this.title = title;
        this.content = content;
    }

    public void edit(String title, String content) {
        this.title = title;
        this.content = content;
    }

    public boolean isAuthor(Long memberId) {
        return author.getId().equals(memberId);
    }

    public void changeHidden(boolean hidden) {
        this.hidden = hidden;
    }
}
