package com.studyon.study.domain;

import com.studyon.member.domain.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 스터디-회원 가입 관계
 * (study_id, member_id) 유니크 제약으로 DB 레벨에서도 중복 가입을 막는다.
 */
@Getter
@Entity
@Table(name = "study_members",
        uniqueConstraints = @UniqueConstraint(name = "uk_study_members", columnNames = {"study_id", "member_id"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudyMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "study_id", nullable = false)
    private Study study;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StudyRole role;

    @Column(name = "joined_at", nullable = false)
    private LocalDateTime joinedAt;

    public StudyMember(Study study, Member member, StudyRole role, LocalDateTime joinedAt) {
        this.study = study;
        this.member = member;
        this.role = role;
        this.joinedAt = joinedAt;
    }

    public boolean isLeader() {
        return role == StudyRole.LEADER;
    }
}
