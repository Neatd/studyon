package com.studyon.coach.domain;

import com.studyon.coach.service.CoachAdvice;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 생성된 코치 리포트. 목록 항목은 줄바꿈으로 이어서 TEXT 컬럼에 저장한다.
 * (항목 안의 줄바꿈은 저장 전에 공백으로 바꾼다)
 */
@Getter
@Entity
@Table(name = "coach_reports")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CoachReport {

    public enum Source {
        /** Gemini 가 생성 */
        AI,
        /** API 키가 없거나 AI 응답이 실패/부적합해서 규칙 기반으로 생성 */
        RULE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Source source;

    @Column(length = 60)
    private String model;

    @Column(nullable = false, length = 300)
    private String headline;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String summary;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String strengths;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String improvements;

    @Column(name = "posture_tips", nullable = false, columnDefinition = "TEXT")
    private String postureTips;

    @Column(name = "next_week_plan", nullable = false, columnDefinition = "TEXT")
    private String nextWeekPlan;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public CoachReport(Long memberId, Source source, String model, CoachAdvice advice) {
        this.memberId = memberId;
        this.source = source;
        this.model = model;
        this.headline = advice.headline();
        this.summary = advice.summary();
        this.strengths = join(advice.strengths());
        this.improvements = join(advice.improvements());
        this.postureTips = join(advice.postureTips());
        this.nextWeekPlan = join(advice.nextWeekPlan());
    }

    public CoachAdvice toAdvice() {
        return new CoachAdvice(headline, summary, split(strengths), split(improvements), split(postureTips), split(nextWeekPlan));
    }

    private static String join(List<String> items) {
        return String.join("\n", items.stream().map(i -> i.replace('\n', ' ').trim()).toList());
    }

    private static List<String> split(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split("\n")).filter(s -> !s.isBlank()).toList();
    }
}
