package com.studyon.studylog.service;

import com.studyon.global.common.PageResponse;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.notification.service.NotificationEvents.GoalAchieved;
import com.studyon.study.domain.Study;
import com.studyon.study.domain.StudyRepository;
import com.studyon.study.service.StudyAccess;
import com.studyon.studylog.domain.LogTime;
import com.studyon.studylog.domain.PostureIssue;
import com.studyon.studylog.domain.RankingTotal;
import com.studyon.studylog.domain.StudyLog;
import com.studyon.studylog.domain.StudyLogRepository;
import com.studyon.studylog.domain.StudyLogTotals;
import com.studyon.studylog.dto.StudyLogDtos.CreateStudyLogRequest;
import com.studyon.studylog.dto.StudyLogDtos.DailyFocus;
import com.studyon.studylog.dto.StudyLogDtos.GoalStatus;
import com.studyon.studylog.dto.StudyLogDtos.HeatmapDay;
import com.studyon.studylog.dto.StudyLogDtos.IssueCount;
import com.studyon.studylog.dto.StudyLogDtos.RankingPeriod;
import com.studyon.studylog.dto.StudyLogDtos.RankingResponse;
import com.studyon.studylog.dto.StudyLogDtos.StudyLogResponse;
import com.studyon.studylog.dto.StudyLogDtos.StudyLogSummary;
import com.studyon.subject.domain.SubjectRepository;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudyLogService {

    private static final Duration MAX_SESSION = Duration.ofHours(24);
    private static final Duration CLOCK_SKEW = Duration.ofMinutes(5);
    private static final int SUMMARY_DAYS = 7;
    private static final int HEATMAP_DAYS = 84; // 12주
    /** 이만큼 이상 공부한 날을 '학습한 날'로 센다 */
    private static final long STREAK_MIN_SECONDS = 10 * 60;

    private final StudyLogRepository studyLogRepository;
    private final MemberRepository memberRepository;
    private final StudyAccess studyAccess;
    private final SubjectRepository subjectRepository;
    private final StudyRepository studyRepository;
    private final Clock clock;
    private final MeterRegistry meterRegistry;
    private final ApplicationEventPublisher events;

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
        // 오프라인에서 모았던 기록을 다시 보낸 경우: 이미 받았으면 그대로 돌려준다 (알림·지표도 다시 안 셈)
        if (request.clientId() != null) {
            var existing = studyLogRepository.findByMemberIdAndClientId(memberId, request.clientId());
            if (existing.isPresent()) {
                meterRegistry.counter("studyon.study_logs.duplicate").increment();
                return StudyLogResponse.from(existing.get());
            }
        }

        Study study = request.studyId() == null ? null
                : studyAccess.requireMember(request.studyId(), memberId).getStudy();
        Long subjectId = request.subjectId() == null ? null
                : subjectRepository.findByIdAndMemberId(request.subjectId(), memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SUBJECT_NOT_FOUND))
                .getId();
        LocalDate today = LocalDate.now(clock);
        long todayBefore = todayFocusSeconds(memberId, today);

        StudyLog log = studyLogRepository.save(new StudyLog(
                memberRepository.getReferenceById(memberId),
                study,
                LocalDateTime.ofInstant(request.startedAt(), clock.getZone()),
                LocalDateTime.ofInstant(request.endedAt(), clock.getZone()),
                request.focusSeconds(),
                request.postureWarnings(),
                request.postureScore(),
                request.postureIssues()));
        log.assignSubject(subjectId); // 위에서 내 과목인지 확인함
        log.assignClientId(request.clientId());
        if (log.getStartedAt().toLocalDate().equals(today)) {
            publishIfGoalReached(memberId, today, todayBefore, todayBefore + log.getFocusSeconds());
        }
        meterRegistry.counter("studyon.study_logs.recorded", "type", study == null ? "personal" : "study").increment();
        meterRegistry.summary("studyon.study_logs.focus_minutes").record(request.focusSeconds() / 60.0);
        if (request.postureScore() != null) {
            meterRegistry.summary("studyon.study_logs.posture_score").record(request.postureScore());
        }
        return StudyLogResponse.from(log);
    }

    public PageResponse<StudyLogResponse> myLogs(Long memberId, Pageable pageable) {
        return PageResponse.of(studyLogRepository.findByMemberId(memberId, pageable), StudyLogResponse::from);
    }

    /**
     * 홈 대시보드: 오늘 통계 + 최근 7일 일별 집중 시간 / 자세 점수 / 자세 문제 종류별 횟수
     */
    public StudyLogSummary summary(Long memberId) {
        LocalDate today = LocalDate.now(clock);
        StudyLogTotals todayTotals = studyLogRepository.sumByMemberSince(memberId, today.atStartOfDay());

        LocalDate firstDay = today.minusDays(SUMMARY_DAYS - 1L);
        Map<LocalDate, DayAccumulator> byDay = new TreeMap<>();
        for (int i = 0; i < SUMMARY_DAYS; i++) {
            byDay.put(firstDay.plusDays(i), new DayAccumulator());
        }
        Map<PostureIssue, Long> issueTotals = new EnumMap<>(PostureIssue.class);
        ScoreAverage weekScore = new ScoreAverage();

        for (StudyLog log : studyLogRepository.findByMemberIdAndStartedAtGreaterThanEqual(memberId, firstDay.atStartOfDay())) {
            DayAccumulator day = byDay.get(log.getStartedAt().toLocalDate());
            if (day == null) {
                continue;
            }
            day.focusSeconds += log.getFocusSeconds();
            day.warnings += log.getPostureWarnings();
            day.score.add(log.getPostureScore(), log.getFocusSeconds());
            weekScore.add(log.getPostureScore(), log.getFocusSeconds());
            log.getPostureIssues().forEach((issue, count) -> issueTotals.merge(issue, count.longValue(), Long::sum));
        }

        List<DailyFocus> daily = new ArrayList<>();
        long weekTotal = 0;
        for (Map.Entry<LocalDate, DayAccumulator> entry : byDay.entrySet()) {
            DayAccumulator day = entry.getValue();
            daily.add(new DailyFocus(entry.getKey(), day.focusSeconds, day.warnings, day.score.result()));
            weekTotal += day.focusSeconds;
        }
        List<IssueCount> weekIssues = issueTotals.entrySet().stream()
                .sorted(Map.Entry.<PostureIssue, Long>comparingByValue().reversed())
                .map(e -> new IssueCount(e.getKey(), e.getKey().label(), e.getValue()))
                .toList();

        return new StudyLogSummary(
                todayTotals.focusSeconds(),
                todayTotals.postureWarnings(),
                todayTotals.sessions(),
                byDay.get(today).score.result(),
                weekTotal,
                weekScore.result(),
                weekIssues,
                daily);
    }

    /** 하루치 집계용 */
    private static final class DayAccumulator {
        long focusSeconds;
        long warnings;
        final ScoreAverage score = new ScoreAverage();
    }

    /** 집중 시간으로 가중평균한 자세 점수. 점수가 있는 세션이 없으면 null */
    static final class ScoreAverage {
        private long weightedSum;
        private long weight;

        void add(Integer score, int focusSeconds) {
            if (score == null || focusSeconds <= 0) {
                return;
            }
            weightedSum += (long) score * focusSeconds;
            weight += focusSeconds;
        }

        Integer result() {
            return weight == 0 ? null : (int) Math.round((double) weightedSum / weight);
        }
    }

    /**
     * 학습 목표 달성률 + 연속 학습일 + 최근 12주 잔디 캘린더
     */
    public GoalStatus goalStatus(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        long goalSeconds = member.getDailyGoalMinutes() * 60L;
        LocalDate today = LocalDate.now(clock);
        LocalDate from = today.minusDays(HEATMAP_DAYS - 1L);

        Map<LocalDate, Long> secondsByDay = new TreeMap<>();
        for (LogTime row : studyLogRepository.findLogTimes(memberId, from.atStartOfDay())) {
            secondsByDay.merge(row.startedAt().toLocalDate(), row.focusSeconds().longValue(), Long::sum);
        }

        List<HeatmapDay> heatmap = new ArrayList<>();
        int achievedThisWeek = 0;
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
            long seconds = secondsByDay.getOrDefault(d, 0L);
            heatmap.add(new HeatmapDay(d, seconds, heatLevel(seconds, goalSeconds)));
            if (!d.isBefore(today.minusDays(6)) && seconds >= goalSeconds) {
                achievedThisWeek++;
            }
        }

        StreakCalculator.Streak streak = StreakCalculator.calculate(secondsByDay, from, today, STREAK_MIN_SECONDS);
        long todaySeconds = secondsByDay.getOrDefault(today, 0L);
        return new GoalStatus(
                member.getDailyGoalMinutes(),
                todaySeconds,
                (int) Math.min(999, todaySeconds * 100 / goalSeconds),
                streak.current(),
                streak.longest(),
                achievedThisWeek,
                heatmap);
    }

    private static int heatLevel(long seconds, long goalSeconds) {
        if (seconds <= 0) return 0;
        if (seconds >= goalSeconds) return 4;
        if (seconds * 2 >= goalSeconds) return 3;
        if (seconds * 4 >= goalSeconds) return 2;
        return 1;
    }

    @Cacheable(cacheNames = "rankings", key = "'member:' + #period + ':' + #limit")
    public List<RankingResponse> memberRanking(RankingPeriod period, int limit) {
        List<RankingTotal> totals = studyLogRepository.rankMemberTotals(
                period.from(LocalDate.now(clock)), PageRequest.of(0, safeLimit(limit)));
        Map<Long, String> names = memberRepository.findAllById(totals.stream().map(RankingTotal::id).toList()).stream()
                .collect(Collectors.toMap(Member::getId, Member::getNickname));
        return toRanking(totals, names);
    }

    @Cacheable(cacheNames = "rankings", key = "'study:' + #period + ':' + #limit")
    public List<RankingResponse> studyRanking(RankingPeriod period, int limit) {
        List<RankingTotal> totals = studyLogRepository.rankStudyTotals(
                period.from(LocalDate.now(clock)), PageRequest.of(0, safeLimit(limit)));
        Map<Long, String> names = studyRepository.findAllById(totals.stream().map(RankingTotal::id).toList()).stream()
                .collect(Collectors.toMap(Study::getId, Study::getName));
        return toRanking(totals, names);
    }

    private static List<RankingResponse> toRanking(List<RankingTotal> totals, Map<Long, String> names) {
        AtomicInteger rank = new AtomicInteger();
        return totals.stream()
                .filter(t -> names.containsKey(t.id())) // 집계와 조회 사이에 탈퇴/삭제된 경우 제외
                .map(t -> new RankingResponse(rank.incrementAndGet(), t.id(), names.get(t.id()), t.totalSeconds()))
                .toList();
    }

    private static int safeLimit(int limit) {
        return Math.min(Math.max(limit, 1), 100);
    }

    private long todayFocusSeconds(Long memberId, LocalDate today) {
        return studyLogRepository.findLogTimes(memberId, today.atStartOfDay()).stream()
                .filter(row -> row.startedAt().toLocalDate().equals(today))
                .mapToLong(row -> row.focusSeconds().longValue())
                .sum();
    }

    /** 이번 기록으로 오늘 목표를 처음 넘겼을 때만 알림 (같은 날 여러 번 오지 않게) */
    private void publishIfGoalReached(Long memberId, LocalDate today, long before, long after) {
        Member member = memberRepository.findById(memberId).orElseThrow();
        long goalSeconds = member.getDailyGoalMinutes() * 60L;
        if (before >= goalSeconds || after < goalSeconds) {
            return;
        }
        LocalDate from = today.minusDays(HEATMAP_DAYS - 1L);
        Map<LocalDate, Long> secondsByDay = new TreeMap<>();
        for (LogTime row : studyLogRepository.findLogTimes(memberId, from.atStartOfDay())) {
            secondsByDay.merge(row.startedAt().toLocalDate(), row.focusSeconds().longValue(), Long::sum);
        }
        int streak = StreakCalculator.calculate(secondsByDay, from, today, STREAK_MIN_SECONDS).current();
        events.publishEvent(new GoalAchieved(memberId, member.getDailyGoalMinutes(), streak));
    }
}
