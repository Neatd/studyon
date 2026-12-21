package com.studyon.analytics;

import com.studyon.analytics.LearningAnalytics.Attempt;
import com.studyon.analytics.LearningAnalytics.Report;
import com.studyon.analytics.LearningAnalytics.Review;
import com.studyon.analytics.LearningAnalytics.Session;
import com.studyon.analytics.LearningAnalytics.SubjectInfo;
import com.studyon.analytics.LearningAnalytics.WeeklyReport;
import com.studyon.flashcard.domain.FlashcardReviewRepository;
import com.studyon.flashcard.domain.ReviewGrade;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.notification.service.NotificationEvents.WeeklyReportReady;
import com.studyon.quiz.domain.QuizAttemptRepository;
import com.studyon.studylog.domain.PostureIssue;
import com.studyon.studylog.domain.StudyLogRepository;
import com.studyon.subject.domain.SubjectRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 학습 분석 리포트: DB 에서 기록을 모아 LearningAnalytics(순수 함수)에 넘긴다 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AnalyticsService {

    /** 패턴 28일 + 비교용 이전 28일 (추이 5주도 이 안에 들어온다) */
    static final int LOOKBACK_DAYS = LearningAnalytics.PATTERN_DAYS * 2;

    private final StudyLogRepository studyLogRepository;
    private final QuizAttemptRepository attemptRepository;
    private final FlashcardReviewRepository reviewRepository;
    private final SubjectRepository subjectRepository;
    private final MemberRepository memberRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public Report report(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        LocalDate today = LocalDate.now(clock);
        LocalDateTime from = today.minusDays(LOOKBACK_DAYS - 1L).atStartOfDay();
        return LearningAnalytics.analyze(sessions(memberId, from), attempts(memberId, from), reviews(memberId, from),
                subjects(memberId), today, member.getDailyGoalMinutes());
    }

    /**
     * 월요일 아침: 지난주에 공부한 회원에게 리포트 알림 (앱 안 알림 + 푸시).
     * 08:41 — 정각 몰림을 피한 시각. 지난주에 아무것도 안 했으면 보내지 않는다.
     */
    @Scheduled(cron = "0 41 8 * * MON", zone = "Asia/Seoul")
    @Transactional
    public void sendWeeklyReports() {
        LocalDate lastMonday = LocalDate.now(clock).with(DayOfWeek.MONDAY).minusWeeks(1);
        List<Long> members = studyLogRepository.findActiveMemberIds(lastMonday.atStartOfDay(), lastMonday.plusWeeks(1).atStartOfDay());
        int sent = 0;
        for (Long memberId : members) {
            WeeklyReport w = weekly(memberId, lastMonday);
            if (w.focusMinutes() > 0) {
                events.publishEvent(notification(memberId, w));
                sent++;
            }
        }
        log.info("weekly_report members={} sent={}", members.size(), sent);
    }

    WeeklyReport weekly(Long memberId, LocalDate start) {
        Member member = memberRepository.findById(memberId).orElseThrow();
        LocalDateTime from = start.minusWeeks(1).atStartOfDay();
        return LearningAnalytics.weekly(sessions(memberId, from), attempts(memberId, from), reviews(memberId, from),
                subjects(memberId), start, member.getDailyGoalMinutes());
    }

    static WeeklyReportReady notification(Long memberId, WeeklyReport w) {
        String change = w.changePercent() == null ? "" : w.changePercent() >= 0 ? " (+" + w.changePercent() + "%)" : " (" + w.changePercent() + "%)";
        StringBuilder body = new StringBuilder(w.studyDays() + "일 공부");
        if (w.bestDay() != null) {
            body.append(" · 가장 많이 한 날 ").append(w.bestDay()).append("요일");
        }
        if (w.postureScore() != null) {
            body.append(" · 자세 ").append(w.postureScore()).append("점");
        }
        body.append(". 시간대별 패턴도 확인해 보세요.");
        return new WeeklyReportReady(memberId, "📊 지난주 " + LearningAnalytics.hm(w.focusMinutes()) + " 공부" + change, body.toString());
    }

    private List<Session> sessions(Long memberId, LocalDateTime from) {
        return studyLogRepository.findByMemberIdAndStartedAtGreaterThanEqual(memberId, from).stream()
                .map(l -> new Session(l.getStartedAt(), l.getEndedAt(), l.getFocusSeconds(), l.getPostureScore(),
                        l.getPostureWarnings(), l.getSubjectId(), issues(l.getPostureIssues())))
                .toList();
    }

    /** 지연 로딩 컬렉션을 트랜잭션 안에서 복사 (EnumMap 복사 생성자는 빈 일반 Map 을 받지 못한다) */
    private static Map<PostureIssue, Integer> issues(Map<PostureIssue, Integer> source) {
        Map<PostureIssue, Integer> copy = new EnumMap<>(PostureIssue.class);
        copy.putAll(source);
        return copy;
    }

    private List<Attempt> attempts(Long memberId, LocalDateTime from) {
        return attemptRepository.findByMemberIdAndCreatedAtGreaterThanEqual(memberId, from).stream()
                .map(a -> new Attempt(a.getCreatedAt(), a.getScore(), a.getTotal()))
                .toList();
    }

    private List<Review> reviews(Long memberId, LocalDateTime from) {
        return reviewRepository.findByMemberIdAndReviewedAtGreaterThanEqual(memberId, from).stream()
                .map(r -> new Review(r.getReviewedAt(), r.getGrade() != ReviewGrade.AGAIN))
                .toList();
    }

    private Map<Long, SubjectInfo> subjects(Long memberId) {
        return subjectRepository.findByMemberIdOrderByCreatedAtAsc(memberId).stream()
                .collect(Collectors.toMap(s -> s.getId(), s -> new SubjectInfo(s.getId(), s.getName(), s.getColor())));
    }
}
