package com.studyon.coach.service;

import com.studyon.coach.service.CoachStats.IssueStat;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.studylog.domain.PostureIssue;
import com.studyon.studylog.domain.StudyLog;
import com.studyon.studylog.domain.StudyLogRepository;
import com.studyon.studylog.service.StudyLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 최근 7일(+ 비교용 그 전 7일) 학습 기록을 코치용 통계로 요약한다.
 */
@Component
@RequiredArgsConstructor
public class CoachStatsCollector {

    private static final int DAYS = 7;

    private final StudyLogRepository studyLogRepository;
    private final MemberRepository memberRepository;
    private final StudyLogService studyLogService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CoachStats collect(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        LocalDate today = LocalDate.now(clock);
        LocalDate weekStart = today.minusDays(DAYS - 1L);
        LocalDate previousStart = weekStart.minusDays(DAYS);
        long goalSeconds = member.getDailyGoalMinutes() * 60L;

        long[] dailySeconds = new long[DAYS];
        long previousSeconds = 0;
        int sessions = 0;
        long warnings = 0;
        long[] secondsByHour = new long[24];
        Map<PostureIssue, Long> issues = new EnumMap<>(PostureIssue.class);
        ScoreAccumulator score = new ScoreAccumulator();
        ScoreAccumulator previousScore = new ScoreAccumulator();

        for (StudyLog log : studyLogRepository.findByMemberIdAndStartedAtGreaterThanEqual(memberId, previousStart.atStartOfDay())) {
            LocalDate day = log.getStartedAt().toLocalDate();
            if (day.isBefore(weekStart)) {
                previousSeconds += log.getFocusSeconds();
                previousScore.add(log.getPostureScore(), log.getFocusSeconds());
                continue;
            }
            int index = (int) (day.toEpochDay() - weekStart.toEpochDay());
            if (index < 0 || index >= DAYS) {
                continue;
            }
            dailySeconds[index] += log.getFocusSeconds();
            sessions++;
            warnings += log.getPostureWarnings();
            secondsByHour[log.getStartedAt().getHour()] += log.getFocusSeconds();
            score.add(log.getPostureScore(), log.getFocusSeconds());
            log.getPostureIssues().forEach((issue, count) -> issues.merge(issue, count.longValue(), Long::sum));
        }

        long total = 0;
        int studyDays = 0;
        int goalDays = 0;
        List<Long> dailyMinutes = new ArrayList<>();
        for (long seconds : dailySeconds) {
            total += seconds;
            if (seconds >= 600) studyDays++;
            if (seconds >= goalSeconds) goalDays++;
            dailyMinutes.add(seconds / 60);
        }
        Integer bestHour = null;
        long bestSeconds = 0;
        for (int h = 0; h < 24; h++) {
            if (secondsByHour[h] > bestSeconds) {
                bestSeconds = secondsByHour[h];
                bestHour = h;
            }
        }
        List<IssueStat> topIssues = issues.entrySet().stream()
                .sorted(Map.Entry.<PostureIssue, Long>comparingByValue().reversed())
                .limit(3)
                .map(e -> new IssueStat(e.getKey(), e.getKey().label(), e.getValue()))
                .toList();

        return new CoachStats(
                total / 60,
                previousSeconds / 60,
                studyDays,
                sessions,
                sessions == 0 ? 0 : (int) (total / 60 / sessions),
                member.getDailyGoalMinutes(),
                goalDays,
                studyLogService.goalStatus(memberId).currentStreak(),
                score.result(),
                previousScore.result(),
                warnings,
                topIssues,
                bestHour,
                dailyMinutes);
    }

    /** 집중 시간 가중평균 */
    private static final class ScoreAccumulator {
        private long weighted;
        private long weight;

        void add(Integer score, int seconds) {
            if (score != null && seconds > 0) {
                weighted += (long) score * seconds;
                weight += seconds;
            }
        }

        Integer result() {
            return weight == 0 ? null : (int) Math.round((double) weighted / weight);
        }
    }
}
