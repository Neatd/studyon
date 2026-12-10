package com.studyon.studylog.dto;

import com.studyon.studylog.domain.StudyLog;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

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
            @NotNull @PositiveOrZero @Max(10_000) Integer postureWarnings
    ) {
    }

    public record StudyLogResponse(
            Long id,
            Long studyId,
            String studyName,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            int focusSeconds,
            int postureWarnings
    ) {
        public static StudyLogResponse from(StudyLog log) {
            return new StudyLogResponse(
                    log.getId(),
                    log.getStudy() == null ? null : log.getStudy().getId(),
                    log.getStudy() == null ? null : log.getStudy().getName(),
                    log.getStartedAt(),
                    log.getEndedAt(),
                    log.getFocusSeconds(),
                    log.getPostureWarnings());
        }
    }

    public record DailyFocus(LocalDate date, long focusSeconds, long postureWarnings) {
    }

    public record StudyLogSummary(
            long todayFocusSeconds,
            long todayPostureWarnings,
            long todaySessions,
            long weekFocusSeconds,
            List<DailyFocus> daily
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
