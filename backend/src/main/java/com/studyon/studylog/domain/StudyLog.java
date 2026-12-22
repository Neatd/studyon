package com.studyon.studylog.domain;

import com.studyon.member.domain.Member;
import com.studyon.study.domain.Study;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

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

    /** 과목 (선택). 과목을 지우면 null 로 바뀐다 */
    @Column(name = "subject_id")
    private Long subjectId;

    /** 브라우저가 만든 기록 번호 (오프라인에서 모았다 올릴 때 중복 방지). 없을 수 있음 */
    @Column(name = "client_id", length = 36)
    private String clientId;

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

    /** 세션 자세 점수 (0~100, 판정한 시간 중 바른 자세였던 시간 비율). 카메라를 못 쓴 세션은 null */
    @Column(name = "posture_score")
    private Integer postureScore;

    /** 자세 문제 종류별 경고 횟수 (AI 코치와 자세 리포트에서 사용) */
    @ElementCollection
    @CollectionTable(name = "study_log_posture_issues", joinColumns = @JoinColumn(name = "study_log_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "issue", length = 30)
    @Column(name = "warning_count", nullable = false)
    private Map<PostureIssue, Integer> postureIssues = new HashMap<>();

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public StudyLog(Member member, Study study, LocalDateTime startedAt, LocalDateTime endedAt,
                    int focusSeconds, int postureWarnings, Integer postureScore, Map<PostureIssue, Integer> postureIssues) {
        this.member = member;
        this.study = study;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.focusSeconds = focusSeconds;
        this.postureWarnings = postureWarnings;
        this.postureScore = postureScore;
        if (postureIssues != null && !postureIssues.isEmpty()) {
            postureIssues.forEach((issue, count) -> {
                if (issue != null && count != null && count > 0) {
                    this.postureIssues.put(issue, count);
                }
            });
        }
    }

    public void assignSubject(Long subjectId) {
        this.subjectId = subjectId;
    }

    public void assignClientId(String clientId) {
        this.clientId = clientId;
    }
}
