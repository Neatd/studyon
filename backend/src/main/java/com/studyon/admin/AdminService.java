package com.studyon.admin;

import com.studyon.global.common.PageResponse;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.post.domain.Post;
import com.studyon.post.domain.PostRepository;
import com.studyon.report.domain.Report;
import com.studyon.report.domain.ReportRepository;
import com.studyon.report.domain.ReportStatus;
import com.studyon.report.domain.ReportTargetType;
import com.studyon.report.service.ReportService;
import com.studyon.study.domain.Study;
import com.studyon.study.domain.StudyRepository;
import com.studyon.studylog.domain.StudyLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 운영자 화면: 핵심 지표와 신고 처리. 호출 전 AdminPolicy 로 운영자인지 확인한다 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminService {

    private static final int DAYS = 14;

    private final MemberRepository memberRepository;
    private final StudyRepository studyRepository;
    private final PostRepository postRepository;
    private final StudyLogRepository studyLogRepository;
    private final ReportRepository reportRepository;
    private final ReportService reportService;
    private final Clock clock;

    public record DailyStat(LocalDate date, long signups, long learners, long sessions, long focusSeconds, Integer postureScore) {
    }

    public record Stats(long members, long studies, long posts, long studyLogs, long openReports,
                        long weeklyActiveMembers, long todayLearners, long avgFocusMinutesPerLearner7d,
                        List<DailyStat> daily) {
    }

    public Stats stats() {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = today.minusDays(DAYS - 1L);
        Map<LocalDate, Long> signups = memberRepository.countSignupsByDay(from.atStartOfDay()).stream()
                .collect(Collectors.toMap(DailyCountRow::getDay, DailyCountRow::getCount));
        Map<LocalDate, DailyLearningRow> learning = studyLogRepository.dailyLearning(from.atStartOfDay()).stream()
                .collect(Collectors.toMap(DailyLearningRow::getDay, Function.identity()));

        List<DailyStat> daily = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
            DailyLearningRow row = learning.get(d);
            daily.add(new DailyStat(d, signups.getOrDefault(d, 0L),
                    row == null ? 0 : row.getLearners(),
                    row == null ? 0 : row.getSessions(),
                    row == null || row.getFocusSeconds() == null ? 0 : row.getFocusSeconds(),
                    row == null || row.getPostureScore() == null ? null : (int) Math.round(row.getPostureScore())));
        }

        List<DailyStat> last7 = daily.subList(daily.size() - 7, daily.size());
        long learnerDays = last7.stream().mapToLong(DailyStat::learners).sum();
        long focus = last7.stream().mapToLong(DailyStat::focusSeconds).sum();

        return new Stats(
                memberRepository.count(), studyRepository.count(), postRepository.count(), studyLogRepository.count(),
                reportRepository.countByStatus(ReportStatus.OPEN),
                memberRepository.countByLastLoginAtAfter(LocalDateTime.now(clock).minusDays(7)),
                daily.getLast().learners(),
                learnerDays == 0 ? 0 : focus / 60 / learnerDays,
                daily);
    }

    public record ReportItem(Long id, ReportTargetType targetType, Long targetId, String targetTitle, String targetLink,
                             boolean targetHidden, boolean targetDeleted, String reason, String reasonLabel, String detail,
                             String reporterNickname, long openReportsOnTarget, ReportStatus status, LocalDateTime createdAt) {
    }

    public PageResponse<ReportItem> reports(ReportStatus status, int page) {
        Page<Report> reports = reportRepository.findByStatusOrderByCreatedAtDesc(status, PageRequest.of(Math.max(0, page), 20));
        List<Report> content = reports.getContent();

        // 대상·신고자를 종류별로 한 번에 조회 (N+1 방지)
        Map<Long, Post> posts = postRepository.findAllById(idsOf(content, ReportTargetType.POST)).stream()
                .collect(Collectors.toMap(Post::getId, Function.identity()));
        Map<Long, Study> studies = studyRepository.findAllById(idsOf(content, ReportTargetType.STUDY)).stream()
                .collect(Collectors.toMap(Study::getId, Function.identity()));
        Map<Long, Member> reporters = memberRepository.findAllById(content.stream().map(Report::getReporterId).distinct().toList()).stream()
                .collect(Collectors.toMap(Member::getId, Function.identity()));

        return PageResponse.of(reports, r -> {
            String title;
            String link;
            boolean hidden;
            boolean deleted;
            if (r.getTargetType() == ReportTargetType.POST) {
                Post p = posts.get(r.getTargetId());
                deleted = p == null;
                title = deleted ? "(삭제된 글)" : "[" + p.getStudy().getName() + "] " + p.getTitle();
                link = deleted ? null : "/posts/" + p.getId();
                hidden = !deleted && p.isHidden();
            } else {
                Study s = studies.get(r.getTargetId());
                deleted = s == null;
                title = deleted ? "(삭제된 스터디)" : s.getName();
                link = deleted ? null : "/studies/" + s.getId();
                hidden = !deleted && s.isHidden();
            }
            Member reporter = reporters.get(r.getReporterId());
            return new ReportItem(r.getId(), r.getTargetType(), r.getTargetId(), title, link, hidden, deleted,
                    r.getReason().name(), r.getReason().label(), r.getDetail(),
                    reporter == null ? "(탈퇴)" : reporter.getNickname(),
                    reportRepository.countByTargetTypeAndTargetIdAndStatus(r.getTargetType(), r.getTargetId(), ReportStatus.OPEN),
                    r.getStatus(), r.getCreatedAt());
        });
    }

    public enum ResolveAction {
        HIDE, DISMISS
    }

    /** 같은 대상의 열린 신고를 모두 함께 처리한다. 문제없음이면 자동 숨김도 풀어준다 */
    @Transactional
    public int resolve(Long reportId, ResolveAction action) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REPORT_NOT_FOUND));
        boolean hide = action == ResolveAction.HIDE;
        reportService.setHidden(report.getTargetType(), report.getTargetId(), hide);
        return reportRepository.resolveAllOpen(report.getTargetType(), report.getTargetId(),
                hide ? ReportStatus.HIDDEN : ReportStatus.DISMISSED, LocalDateTime.now(clock));
    }

    private static List<Long> idsOf(List<Report> reports, ReportTargetType type) {
        return reports.stream().filter(r -> r.getTargetType() == type).map(Report::getTargetId).distinct().toList();
    }
}
