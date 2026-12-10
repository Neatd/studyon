package com.studyon.study.board;

import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.presence.PresenceService;
import com.studyon.study.domain.Study;
import com.studyon.study.domain.StudyMember;
import com.studyon.study.domain.StudyMemberRepository;
import com.studyon.study.domain.StudyRole;
import com.studyon.study.service.StudyAccess;
import com.studyon.studylog.domain.MemberWeekRow;
import com.studyon.studylog.domain.StudyLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 스터디 진행 현황판: 이번 주(월~일) 멤버별 공부 시간과 주간 목표 달성률.
 * 스터디방 안에서 공부한 시간만이 아니라 멤버의 전체 집중 시간을 센다 — 스터디는 "서로의 공부를 지켜봐 주는" 모임이라서.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudyBoardService {

    static final int MIN_WEEKLY_GOAL = 60;
    static final int MAX_WEEKLY_GOAL = 70 * 60;

    private final StudyAccess studyAccess;
    private final StudyMemberRepository studyMemberRepository;
    private final StudyLogRepository studyLogRepository;
    private final PresenceService presenceService;
    private final Clock clock;

    public record MemberProgress(Long memberId, String nickname, StudyRole role, long weekSeconds, long todaySeconds,
                                 Integer goalPercent, boolean studyingNow, LocalDateTime lastStudiedAt) {
    }

    public record StudyBoard(LocalDate weekStart, LocalDate weekEnd, Integer weeklyGoalMinutes, long totalWeekSeconds,
                             int achievedMembers, int studyingNow, List<MemberProgress> members) {
    }

    public StudyBoard board(Long studyId, Long memberId) {
        Study study = studyAccess.requireMember(studyId, memberId).getStudy();
        LocalDate today = LocalDate.now(clock);
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        List<StudyMember> members = studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(studyId);
        Map<Long, MemberWeekRow> rows = studyLogRepository.sumWeekByMembers(
                        members.stream().map(sm -> sm.getMember().getId()).toList(),
                        weekStart.atStartOfDay(), today.atStartOfDay())
                .stream()
                .collect(Collectors.toMap(MemberWeekRow::getMemberId, Function.identity()));

        Integer goal = study.getWeeklyGoalMinutes();
        List<MemberProgress> progress = members.stream()
                .map(sm -> {
                    Long id = sm.getMember().getId();
                    MemberWeekRow row = rows.get(id);
                    long week = row == null || row.getWeekSeconds() == null ? 0 : row.getWeekSeconds();
                    long todaySec = row == null || row.getTodaySeconds() == null ? 0 : row.getTodaySeconds();
                    Integer percent = goal == null ? null : (int) Math.min(999, week * 100 / (goal * 60L));
                    return new MemberProgress(id, sm.getMember().getNickname(), sm.getRole(), week, todaySec, percent,
                            presenceService.isStudying(id), row == null ? null : row.getLastStudiedAt());
                })
                .sorted(Comparator.comparingLong(MemberProgress::weekSeconds).reversed())
                .toList();

        return new StudyBoard(weekStart, weekStart.plusDays(6), goal,
                progress.stream().mapToLong(MemberProgress::weekSeconds).sum(),
                (int) progress.stream().filter(p -> p.goalPercent() != null && p.goalPercent() >= 100).count(),
                (int) progress.stream().filter(MemberProgress::studyingNow).count(),
                progress);
    }

    /** 스터디장만. null 이면 목표 해제 */
    @Transactional
    public void changeWeeklyGoal(Long studyId, Long memberId, Integer minutes) {
        if (minutes != null && (minutes < MIN_WEEKLY_GOAL || minutes > MAX_WEEKLY_GOAL)) {
            throw new BusinessException(ErrorCode.INVALID_WEEKLY_GOAL);
        }
        studyAccess.requireLeader(studyId, memberId).changeWeeklyGoal(minutes);
    }
}
