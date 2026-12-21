package com.studyon.game;

import com.studyon.flashcard.domain.FlashcardReviewRepository;
import com.studyon.game.Badges.Badge;
import com.studyon.game.Badges.Stats;
import com.studyon.game.Xp.Activity;
import com.studyon.game.Xp.Level;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.notebook.domain.NotebookMessageRepository;
import com.studyon.notification.service.NotificationEvents.BadgeEarned;
import com.studyon.quiz.domain.QuizAttempt;
import com.studyon.quiz.domain.QuizAttemptRepository;
import com.studyon.study.domain.StudyMemberRepository;
import com.studyon.study.service.StudyAccess;
import com.studyon.studylog.domain.LogTime;
import com.studyon.studylog.domain.StudyLogRepository;
import com.studyon.studylog.service.StreakCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 게임 요소: 레벨(누적 XP) · 배지 · 주간 리그.
 * XP 는 기록에서 계산하고, 배지는 처음 조건을 채운 걸 확인한 순간 저장하고 알림을 보낸다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class GameService {

    static final LocalDateTime BEGINNING = LocalDateTime.of(2000, 1, 1, 0, 0);
    static final long STUDY_DAY_SECONDS = 10 * 60;
    static final int LEAGUE_SIZE = 30;

    private final ActivityTotals activityTotals;
    private final StudyLogRepository studyLogRepository;
    private final QuizAttemptRepository attemptRepository;
    private final FlashcardReviewRepository reviewRepository;
    private final StudyMemberRepository studyMemberRepository;
    private final NotebookMessageRepository messageRepository;
    private final MemberBadgeRepository badgeRepository;
    private final MemberRepository memberRepository;
    private final StudyAccess studyAccess;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public record BadgeView(String code, String emoji, String name, String description, boolean earned, long progress, long target,
                            LocalDateTime earnedAt) {
    }

    /** 이번 주(월~일) 요약 — 공유 카드에도 쓴다 */
    public record WeekSummary(LocalDate start, LocalDate end, long xp, long focusMinutes, long quizzes, long cards, int studyDays,
                              Integer globalRank, int players) {
    }

    public record Profile(String nickname, Level level, int levelProgressPercent, WeekSummary week, int longestStreak,
                          List<BadgeView> badges, List<String> newlyEarned) {
    }

    public record LeagueEntry(int rank, Long memberId, String nickname, long xp, boolean me) {
    }

    public record League(LocalDate start, LocalDate end, String scope, int players, List<LeagueEntry> top, LeagueEntry me) {
    }

    public Profile profile(Long memberId) {
        Member member = memberRepository.findById(memberId).orElseThrow();
        Activity total = activityTotals.of(Set.of(memberId), BEGINNING, LocalDateTime.now(clock).plusDays(1))
                .getOrDefault(memberId, Activity.NONE);
        Level level = Xp.level(Xp.of(total));

        // 배지용 통계
        List<LogTime> logs = studyLogRepository.findLogTimes(memberId, BEGINNING);
        LocalDate today = LocalDate.now(clock);
        TreeMap<LocalDate, Long> byDay = new TreeMap<>();
        boolean nightOwl = false;
        boolean earlyBird = false;
        for (LogTime l : logs) {
            byDay.merge(l.startedAt().toLocalDate(), l.focusSeconds().longValue(), Long::sum);
            int hour = l.startedAt().getHour();
            if (l.focusSeconds() >= 600) {
                nightOwl |= hour < 4;
                earlyBird |= hour >= 5 && hour < 7;
            }
        }
        LocalDate first = byDay.isEmpty() ? today : byDay.firstKey();
        int longest = StreakCalculator.calculate(byDay, first, today, STUDY_DAY_SECONDS).longest();
        List<QuizAttempt> attempts = attemptRepository.findByMemberId(memberId);
        boolean perfect = attempts.stream().anyMatch(a -> a.getTotal() >= 5 && a.getScore() == a.getTotal());
        Stats stats = new Stats(total.focusSeconds() / 60, longest, attempts.size(), perfect, reviewRepository.countByMemberId(memberId),
                nightOwl, earlyBird, studyMemberRepository.findByMemberId(memberId, PageRequest.of(0, 1)).getTotalElements(),
                messageRepository.countTutorReplies(memberId));

        List<BadgeView> badges = new ArrayList<>();
        List<String> newlyEarned = new ArrayList<>();
        Map<String, MemberBadge> stored = badgeRepository.findByMemberId(memberId).stream()
                .collect(Collectors.toMap(MemberBadge::getCode, Function.identity()));
        LocalDateTime now = LocalDateTime.now(clock);
        for (Badge b : Badges.evaluate(stats)) {
            MemberBadge saved = stored.get(b.code());
            if (b.earned() && saved == null) {
                saved = badgeRepository.save(new MemberBadge(memberId, b.code(), now));
                newlyEarned.add(b.code());
                events.publishEvent(new BadgeEarned(memberId, b.emoji(), b.name(), b.description()));
            }
            // 한 번 받은 배지는 기록이 지워져도(예: 문제집 삭제) 유지
            boolean earned = b.earned() || saved != null;
            badges.add(new BadgeView(b.code(), b.emoji(), b.name(), b.description(), earned, earned ? b.target() : b.progress(),
                    b.target(), saved == null ? null : saved.getEarnedAt()));
        }

        // 이번 주
        LocalDate weekStart = today.with(DayOfWeek.MONDAY);
        LocalDateTime from = weekStart.atStartOfDay();
        LocalDateTime to = from.plusDays(7);
        Map<Long, Activity> everyone = activityTotals.all(from, to);
        Activity mine = everyone.getOrDefault(memberId, Activity.NONE);
        int studyDays = (int) byDay.entrySet().stream()
                .filter(e -> !e.getKey().isBefore(weekStart) && e.getKey().isBefore(weekStart.plusDays(7)) && e.getValue() >= STUDY_DAY_SECONDS)
                .count();
        List<LeagueEntry> ranked = rank(everyone, memberId);
        Integer myRank = ranked.stream().filter(LeagueEntry::me).map(LeagueEntry::rank).findFirst().orElse(null);
        WeekSummary week = new WeekSummary(weekStart, weekStart.plusDays(6), Xp.of(mine), mine.focusSeconds() / 60, mine.quizzes(),
                mine.reviews(), studyDays, Xp.of(mine) > 0 ? myRank : null, ranked.size());

        return new Profile(member.getNickname(), level, level.progressPercent(), week, longest, badges, newlyEarned);
    }

    /** 이번 주 XP 리그: studyId 가 없으면 전체(이번 주 활동한 회원), 있으면 그 스터디 멤버 전원 */
    @Transactional(readOnly = true)
    public League league(Long memberId, Long studyId) {
        LocalDate weekStart = LocalDate.now(clock).with(DayOfWeek.MONDAY);
        LocalDateTime from = weekStart.atStartOfDay();
        LocalDateTime to = from.plusDays(7);
        Map<Long, Activity> activity;
        if (studyId == null) {
            activity = activityTotals.all(from, to);
        } else {
            studyAccess.requireMember(studyId, memberId);
            Set<Long> members = studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(studyId).stream()
                    .map(sm -> sm.getMember().getId()).collect(Collectors.toSet());
            activity = new HashMap<>(activityTotals.of(members, from, to));
            members.forEach(id -> activity.putIfAbsent(id, Activity.NONE)); // 이번 주 아직 안 한 멤버도 보이게
        }
        List<LeagueEntry> ranked = rank(activity, memberId);
        List<LeagueEntry> top = ranked.stream().limit(LEAGUE_SIZE).toList();
        LeagueEntry me = ranked.stream().filter(LeagueEntry::me).findFirst().orElse(null);
        // 닉네임은 보여줄 사람만 한 번에 조회
        Set<Long> ids = new HashSet<>();
        top.forEach(e -> ids.add(e.memberId()));
        if (me != null) {
            ids.add(me.memberId());
        }
        Map<Long, String> names = memberRepository.findAllById(ids).stream().collect(Collectors.toMap(Member::getId, Member::getNickname));
        Function<LeagueEntry, LeagueEntry> named = e -> new LeagueEntry(e.rank(), e.memberId(), names.getOrDefault(e.memberId(), "(탈퇴)"), e.xp(), e.me());
        return new League(weekStart, weekStart.plusDays(6), studyId == null ? "GLOBAL" : "STUDY", ranked.size(),
                top.stream().map(named).toList(), me == null ? null : named.apply(me));
    }

    /** 같은 XP 는 같은 등수(1, 1, 3), 표시는 회원 번호순으로 고정 */
    static List<LeagueEntry> rank(Map<Long, Activity> activity, Long memberId) {
        List<Map.Entry<Long, Long>> xp = activity.entrySet().stream()
                .map(e -> Map.entry(e.getKey(), Xp.of(e.getValue())))
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .toList();
        List<LeagueEntry> out = new ArrayList<>();
        for (int i = 0; i < xp.size(); i++) {
            Map.Entry<Long, Long> e = xp.get(i);
            int rank = i > 0 && out.get(i - 1).xp() == e.getValue() ? out.get(i - 1).rank() : i + 1;
            out.add(new LeagueEntry(rank, e.getKey(), null, e.getValue(), e.getKey().equals(memberId)));
        }
        return out;
    }
}
