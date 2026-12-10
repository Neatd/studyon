package com.studyon.studylog.service;

import com.studyon.global.common.PageResponse;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.MemberRepository;
import com.studyon.study.domain.Study;
import com.studyon.study.service.StudyAccess;
import com.studyon.studylog.domain.StudyLog;
import com.studyon.studylog.domain.StudyLogRepository;
import com.studyon.studylog.domain.StudyLogTotals;
import com.studyon.studylog.dto.StudyLogDtos.CreateStudyLogRequest;
import com.studyon.studylog.dto.StudyLogDtos.DailyFocus;
import com.studyon.studylog.dto.StudyLogDtos.RankingPeriod;
import com.studyon.studylog.dto.StudyLogDtos.RankingResponse;
import com.studyon.studylog.dto.StudyLogDtos.StudyLogResponse;
import com.studyon.studylog.dto.StudyLogDtos.StudyLogSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudyLogService {

    private static final Duration MAX_SESSION = Duration.ofHours(24);
    private static final Duration CLOCK_SKEW = Duration.ofMinutes(5);
    private static final int SUMMARY_DAYS = 7;

    private final StudyLogRepository studyLogRepository;
    private final MemberRepository memberRepository;
    private final StudyAccess studyAccess;
    private final Clock clock;

    /**
     * 집중 세션 종료 시 프론트가 기록을 보낸다.
     * 클라이언트 값을 그대로 믿지 않고 시간 범위를 검증한다 (랭킹 조작 방지).
     */
    @Transactional
    public StudyLogResponse record(Long memberId, CreateStudyLogRequest request) {
        Instant now = clock.instant();
        Duration session = Duration.between(request.startedAt(), request.endedAt());
        boolean invalid = session.isNegative() || session.isZero()
                || session.compareTo(MAX_SESSION) > 0
                || request.endedAt().isAfter(now.plus(CLOCK_SKEW))
                || request.focusSeconds() > session.toSeconds() + 60;
        if (invalid) {
            throw new BusinessException(ErrorCode.INVALID_STUDY_LOG);
        }

        Study study = request.studyId() == null ? null
                : studyAccess.requireMember(request.studyId(), memberId).getStudy();

        StudyLog log = studyLogRepository.save(new StudyLog(
                memberRepository.getReferenceById(memberId),
                study,
                LocalDateTime.ofInstant(request.startedAt(), clock.getZone()),
                LocalDateTime.ofInstant(request.endedAt(), clock.getZone()),
                request.focusSeconds(),
                request.postureWarnings()));
        return StudyLogResponse.from(log);
    }

    public PageResponse<StudyLogResponse> myLogs(Long memberId, Pageable pageable) {
        return PageResponse.of(studyLogRepository.findByMemberId(memberId, pageable), StudyLogResponse::from);
    }

    /**
     * 홈 대시보드: 오늘 통계 + 최근 7일 일별 집중 시간
     */
    public StudyLogSummary summary(Long memberId) {
        LocalDate today = LocalDate.now(clock);
        StudyLogTotals todayTotals = studyLogRepository.sumByMemberSince(memberId, today.atStartOfDay());

        LocalDate firstDay = today.minusDays(SUMMARY_DAYS - 1L);
        Map<LocalDate, long[]> byDay = new TreeMap<>();
        for (int i = 0; i < SUMMARY_DAYS; i++) {
            byDay.put(firstDay.plusDays(i), new long[]{0, 0});
        }
        for (StudyLog log : studyLogRepository.findByMemberIdAndStartedAtGreaterThanEqual(memberId, firstDay.atStartOfDay())) {
            long[] totals = byDay.get(log.getStartedAt().toLocalDate());
            if (totals != null) {
                totals[0] += log.getFocusSeconds();
                totals[1] += log.getPostureWarnings();
            }
        }

        List<DailyFocus> daily = new ArrayList<>();
        long weekTotal = 0;
        for (Map.Entry<LocalDate, long[]> entry : byDay.entrySet()) {
            daily.add(new DailyFocus(entry.getKey(), entry.getValue()[0], entry.getValue()[1]));
            weekTotal += entry.getValue()[0];
        }
        return new StudyLogSummary(
                todayTotals.focusSeconds(),
                todayTotals.postureWarnings(),
                todayTotals.sessions(),
                weekTotal,
                daily);
    }

    public List<RankingResponse> memberRanking(RankingPeriod period, int limit) {
        LocalDateTime from = period.from(LocalDate.now(clock));
        AtomicInteger rank = new AtomicInteger();
        return studyLogRepository.rankMembers(from, PageRequest.of(0, safeLimit(limit))).stream()
                .map(row -> new RankingResponse(rank.incrementAndGet(), row.memberId(), row.nickname(), row.totalSeconds()))
                .toList();
    }

    public List<RankingResponse> studyRanking(RankingPeriod period, int limit) {
        LocalDateTime from = period.from(LocalDate.now(clock));
        AtomicInteger rank = new AtomicInteger();
        return studyLogRepository.rankStudies(from, PageRequest.of(0, safeLimit(limit))).stream()
                .map(row -> new RankingResponse(rank.incrementAndGet(), row.studyId(), row.studyName(), row.totalSeconds()))
                .toList();
    }

    private static int safeLimit(int limit) {
        return Math.min(Math.max(limit, 1), 100);
    }
}
