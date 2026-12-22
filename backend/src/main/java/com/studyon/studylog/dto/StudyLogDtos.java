package com.studyon.studylog.dto;

import com.studyon.studylog.domain.PostureIssue;
import com.studyon.studylog.domain.StudyLog;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class StudyLogDtos {

    private StudyLogDtos() {
    }

    /**
     * 시각은 Instant(UTC, 예: 2026-12-08T04:00:00Z) 로 받아 서버에서 한국 시간으로 변환한다.
     * 브라우저의 Date.toISOString() 값을 그대로 보내면 된다.
     */
    public record CreateStudyLogRequest(
            Long studyId,
            @NotNull Instant startedAt,
            @NotNull Instant endedAt,
            @NotNull @PositiveOrZero @Max(86_400) Integer focusSeconds,
            @NotNull @PositiveOrZero @Max(10_000) Integer postureWarnings,
            @Min(0) @Max(100) Integer postureScore,
            Map<PostureIssue, @PositiveOrZero @Max(10_000) Integer> postureIssues,
            Long subjectId,
            /** 브라우저가 기록마다 만든 번호. 같은 번호로 다시 보내면 새로 저장하지 않고 처음 기록을 돌려준다 (오프라인 재전송) */
            @Pattern(regexp = "[A-Za-z0-9-]{8,36}") String clientId
    ) {
    }

    public record StudyLogResponse(
            Long id,
            Long studyId,
            String studyName,
            Long subjectId,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            int focusSeconds,
            int postureWarnings,
            Integer postureScore
    ) {
        public static StudyLogResponse from(StudyLog log) {
            return new StudyLogResponse(
                    log.getId(),
                    log.getStudy() == null ? null : log.getStudy().getId(),
                    log.getStudy() == null ? null : log.getStudy().getName(),
                    log.getSubjectId(),
                    log.getStartedAt(),
                    log.getEndedAt(),
                    log.getFocusSeconds(),
                    log.getPostureWarnings(),
                    log.getPostureScore());
        }
    }

    public record DailyFocus(LocalDate date, long focusSeconds, long postureWarnings, Integer postureScore) {
    }

    public record IssueCount(PostureIssue code, String label, long count) {
    }

    /**
     * 홈 대시보드 요약
     * postureScore 는 집중 시간으로 가중평균한 자세 점수 (긴 세션의 점수가 더 크게 반영됨)
     */
    public record StudyLogSummary(
            long todayFocusSeconds,
            long todayPostureWarnings,
            long todaySessions,
            Integer todayPostureScore,
            long weekFocusSeconds,
            Integer weekPostureScore,
            List<IssueCount> weekIssues,
            List<DailyFocus> daily
    ) {
    }

    /** 잔디 캘린더 한 칸. level 0~4 = 목표 대비 학습량 (0: 안 함, 4: 목표 달성) */
    public record HeatmapDay(LocalDate date, long focusSeconds, int level) {
    }

    public record GoalStatus(
            int dailyGoalMinutes,
            long todayFocusSeconds,
            int todayGoalPercent,
            int currentStreak,
            int longestStreak,
            int goalAchievedDaysThisWeek,
            List<HeatmapDay> heatmap
    ) {
    }

    public enum RankingPeriod {
        DAY(0), WEEK(6), MONTH(29);

        private final int daysBack;

        RankingPeriod(int daysBack) {
            this.daysBack = daysBack;
        }

        public LocalDateTime from(LocalDate today) {
            return today.minusDays(daysBack).atStartOfDay();
        }
    }

    public record RankingResponse(
            int rank,
            Long id,
            String name,
            long totalSeconds
    ) {
    }
}
