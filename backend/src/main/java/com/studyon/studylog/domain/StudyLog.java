package com.studyon.studylog.domain;

import com.studyon.member.domain.Member;
import com.studyon.study.domain.Study;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * 학습 기록 한 건 = 집중 세션 한 번
 * (기존 홈 화면의 "오늘 학습 시간 0시간 32분", "자세교정 4회" 는 하드코딩된 가짜 값이었음 → 실제 데이터로)
 */
@Getter
@Entity
@Table(name = "study_logs")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudyLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    /** 개인 공부면 null, 스터디 화상방에서 공부했으면 해당 스터디 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "study_id")
    private Study study;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "ended_at", nullable = false)
    private LocalDateTime endedAt;

    /** 일시정지를 뺀 실제 집중 시간(초) */
    @Column(name = "focus_seconds", nullable = false)
    private int focusSeconds;

    /** 세션 동안 받은 자세 경고 횟수 */
    @Column(name = "posture_warnings", nullable = false)
    private int postureWarnings;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public StudyLog(Member member, Study study, LocalDateTime startedAt, LocalDateTime endedAt,
                    int focusSeconds, int postureWarnings) {
        this.member = member;
        this.study = study;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.focusSeconds = focusSeconds;
        this.postureWarnings = postureWarnings;
    }
}
