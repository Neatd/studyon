package com.studyon.coach.service;

import com.studyon.coach.domain.CoachReport;
import com.studyon.coach.domain.CoachReportRepository;
import com.studyon.global.config.AppProperties;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * AI 학습 코치
 * 1) 최근 7일 통계 계산 → 2) Gemini 로 리포트 생성 (실패 시 규칙 기반) → 3) 저장
 * 외부 API 호출 중에는 DB 트랜잭션을 잡지 않도록, 통계 조회와 저장을 각각 짧은 트랜잭션으로 나눈다.
 */
@Service
@RequiredArgsConstructor
public class CoachService {

    private final CoachStatsCollector statsCollector;
    private final GeminiCoach geminiCoach;
    private final RuleBasedCoach ruleBasedCoach;
    private final CoachReportRepository reportRepository;
    private final AppProperties properties;
    private final Clock clock;
    private final MeterRegistry meterRegistry;

    public record CoachReportResponse(
            Long id,
            CoachReport.Source source,
            String model,
            LocalDateTime createdAt,
            String headline,
            String summary,
            List<String> strengths,
            List<String> improvements,
            List<String> postureTips,
            List<String> nextWeekPlan,
            int remainingToday
    ) {
    }

    public CoachReportResponse generate(Long memberId) {
        long usedToday = reportRepository.countByMemberIdAndCreatedAtGreaterThanEqual(memberId, startOfToday());
        int limit = properties.coach().dailyLimitPerMember();
        if (usedToday >= limit) {
            throw new BusinessException(ErrorCode.COACH_DAILY_LIMIT);
        }
        CoachStats stats = statsCollector.collect(memberId);
        if (!stats.hasData()) {
            throw new BusinessException(ErrorCode.COACH_NOT_ENOUGH_DATA);
        }

        Timer.Sample sample = Timer.start(meterRegistry);
        Optional<CoachAdvice> aiAdvice = geminiCoach.advise(stats);
        CoachReport report = aiAdvice
                .map(advice -> new CoachReport(memberId, CoachReport.Source.AI, geminiCoach.model(), advice))
                .orElseGet(() -> new CoachReport(memberId, CoachReport.Source.RULE, null, ruleBasedCoach.advise(stats)));
        // AI 성공률과 응답 시간을 source(AI/RULE)별로 기록 → 대체(RULE) 비율이 높아지면 Gemini 장애/검증 실패를 의심
        sample.stop(meterRegistry.timer("studyon.coach.generate", "source", report.getSource().name()));
        CoachReport saved = reportRepository.save(report);
        return toResponse(saved, (int) Math.max(0, limit - usedToday - 1));
    }

    public Optional<CoachReportResponse> latest(Long memberId) {
        long usedToday = reportRepository.countByMemberIdAndCreatedAtGreaterThanEqual(memberId, startOfToday());
        int remaining = (int) Math.max(0, properties.coach().dailyLimitPerMember() - usedToday);
        return reportRepository.findFirstByMemberIdOrderByCreatedAtDesc(memberId)
                .map(report -> toResponse(report, remaining));
    }

    private LocalDateTime startOfToday() {
        return LocalDate.now(clock).atStartOfDay();
    }

    private static CoachReportResponse toResponse(CoachReport report, int remaining) {
        CoachAdvice a = report.toAdvice();
        return new CoachReportResponse(report.getId(), report.getSource(), report.getModel(), report.getCreatedAt(),
                a.headline(), a.summary(), a.strengths(), a.improvements(), a.postureTips(), a.nextWeekPlan(), remaining);
    }
}
