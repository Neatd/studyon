package com.studyon.game;

import com.studyon.game.StudyChallenge.Metric;
import com.studyon.game.Xp.Activity;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Member;
import com.studyon.notification.service.NotificationEvents.ChallengeStarted;
import com.studyon.study.domain.Study;
import com.studyon.study.domain.StudyMember;
import com.studyon.study.domain.StudyMemberRepository;
import com.studyon.study.service.StudyAccess;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 스터디 챌린지: 스터디원 누구나 "N일 동안 각자 목표 채우기"를 연다.
 * 진행도는 기간 동안의 기록에서 계산하므로 따로 쌓지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChallengeService {

    static final int MAX_ACTIVE = 3;
    /** 끝난 챌린지도 일주일은 결과를 보여준다 */
    static final int SHOW_ENDED_DAYS = 7;

    private final StudyChallengeRepository challengeRepository;
    private final StudyMemberRepository studyMemberRepository;
    private final ActivityTotals activityTotals;
    private final StudyAccess studyAccess;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public record CreateRequest(@NotBlank @Size(max = 60) String title, @NotNull Metric metric,
                                @NotNull @Min(1) @Max(100_000) Integer target, @NotNull @Min(1) @Max(30) Integer days) {
    }

    public record Progress(Long memberId, String nickname, long value, int percent, boolean done, boolean me) {
    }

    public record ChallengeView(Long id, String title, Metric metric, String metricLabel, String unit, int target,
                                LocalDate startDate, LocalDate endDate, String status, int daysLeft, Long creatorId,
                                boolean canDelete, int completed, int participants, Progress mine, List<Progress> members) {
    }

    public List<ChallengeView> list(Long memberId, Long studyId) {
        Study study = studyAccess.getStudy(studyId);
        studyAccess.requireMember(studyId, memberId);
        LocalDate today = LocalDate.now(clock);
        List<StudyMember> members = studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(studyId);
        return challengeRepository.findByStudyIdAndEndDateGreaterThanEqualOrderByEndDateAscIdDesc(studyId, today.minusDays(SHOW_ENDED_DAYS))
                .stream()
                .sorted(Comparator.comparing((StudyChallenge c) -> c.getEndDate().isBefore(today)).thenComparing(StudyChallenge::getEndDate))
                .map(c -> view(c, members, memberId, study.isLeader(memberId), today))
                .toList();
    }

    @Transactional
    public ChallengeView create(Long memberId, Long studyId, CreateRequest request) {
        Study study = studyAccess.getStudy(studyId);
        StudyMember me = studyAccess.requireMember(studyId, memberId);
        LocalDate today = LocalDate.now(clock);
        if (challengeRepository.countByStudyIdAndEndDateGreaterThanEqual(studyId, today) >= MAX_ACTIVE) {
            throw new BusinessException(ErrorCode.TOO_MANY_CHALLENGES);
        }
        StudyChallenge c = challengeRepository.save(new StudyChallenge(studyId, memberId, request.title().trim(), request.metric(),
                request.target(), today, today.plusDays(request.days() - 1), LocalDateTime.now(clock)));
        Member creator = me.getMember();
        events.publishEvent(new ChallengeStarted(studyId, study.getName(), memberId, creator.getNickname(), c.getTitle(),
                request.metric().label() + " " + request.target() + request.metric().unit(), request.days()));
        return view(c, studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(studyId), memberId, study.isLeader(memberId), today);
    }

    @Transactional
    public void delete(Long memberId, Long studyId, Long challengeId) {
        Study study = studyAccess.getStudy(studyId);
        studyAccess.requireMember(studyId, memberId);
        StudyChallenge c = challengeRepository.findById(challengeId)
                .filter(x -> x.getStudyId().equals(studyId))
                .orElseThrow(() -> new BusinessException(ErrorCode.CHALLENGE_NOT_FOUND));
        if (!c.getCreatorId().equals(memberId) && !study.isLeader(memberId)) {
            throw new BusinessException(ErrorCode.NOT_CHALLENGE_OWNER);
        }
        challengeRepository.delete(c);
    }

    private ChallengeView view(StudyChallenge c, List<StudyMember> members, Long memberId, boolean leader, LocalDate today) {
        Set<Long> ids = members.stream().map(sm -> sm.getMember().getId()).collect(Collectors.toSet());
        Map<Long, Activity> activity = activityTotals.of(ids, c.getStartDate().atStartOfDay(), c.getEndDate().plusDays(1).atStartOfDay());
        List<Progress> progress = members.stream()
                .map(sm -> {
                    Long id = sm.getMember().getId();
                    long value = c.getMetric().valueOf(activity.getOrDefault(id, Activity.NONE));
                    int percent = (int) Math.min(100, value * 100 / Math.max(1, c.getTarget()));
                    return new Progress(id, sm.getMember().getNickname(), value, percent, value >= c.getTarget(), id.equals(memberId));
                })
                .sorted(Comparator.comparingLong(Progress::value).reversed().thenComparing(Progress::nickname))
                .toList();
        String status = today.isBefore(c.getStartDate()) ? "UPCOMING" : today.isAfter(c.getEndDate()) ? "ENDED" : "ACTIVE";
        int daysLeft = (int) Math.max(0, ChronoUnit.DAYS.between(today, c.getEndDate()) + 1);
        int completed = (int) progress.stream().filter(Progress::done).count();
        return new ChallengeView(c.getId(), c.getTitle(), c.getMetric(), c.getMetric().label(), c.getMetric().unit(), c.getTarget(),
                c.getStartDate(), c.getEndDate(), status, "ENDED".equals(status) ? 0 : daysLeft, c.getCreatorId(),
                c.getCreatorId().equals(memberId) || leader, completed, progress.size(),
                progress.stream().filter(Progress::me).findFirst().orElse(null), progress);
    }
}
