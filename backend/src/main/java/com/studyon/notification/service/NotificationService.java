package com.studyon.notification.service;

import com.studyon.global.common.PageResponse;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.notification.domain.Notification;
import com.studyon.notification.domain.NotificationRepository;
import com.studyon.notification.domain.NotificationType;
import com.studyon.notification.service.NotificationEvents.BadgeEarned;
import com.studyon.notification.service.NotificationEvents.ChallengeStarted;
import com.studyon.notification.service.NotificationEvents.GoalAchieved;
import com.studyon.notification.service.NotificationEvents.PostCreated;
import com.studyon.notification.service.NotificationEvents.QuizShared;
import com.studyon.notification.service.NotificationEvents.TogetherStarted;
import com.studyon.notification.service.NotificationEvents.StudyJoined;
import com.studyon.notification.service.NotificationEvents.SecurityNotice;
import com.studyon.notification.service.NotificationEvents.SystemAlert;
import com.studyon.notification.service.NotificationEvents.WeeklyReportReady;
import com.studyon.global.mail.MailService;
import com.studyon.push.PushMessage;
import com.studyon.push.PushService;
import com.studyon.study.domain.StudyMemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 앱 안 알림.
 * 이벤트는 발행한 쪽 트랜잭션 안에서 동기로 처리한다 (원래 작업이 롤백되면 알림도 함께 롤백 → 유령 알림 없음).
 * 브라우저는 30초마다 안 읽은 개수만 조회한다 (WebSocket 없이 인스턴스 1대에서 충분히 가벼운 방식).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class NotificationService {

    static final Set<Integer> STREAK_MILESTONES = Set.of(3, 7, 14, 30, 50, 100, 200, 365);
    private static final int RETENTION_DAYS = 60;

    private final NotificationRepository notificationRepository;
    private final StudyMemberRepository studyMemberRepository;
    private final PushService pushService;
    private final MailService mailService;
    private final Clock clock;

    public record NotificationResponse(Long id, NotificationType type, String title, String body, String link,
                                       boolean read, LocalDateTime createdAt) {
        static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getBody(), n.getLink(), n.isRead(), n.getCreatedAt());
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(Long memberId, int page, int size) {
        return PageResponse.of(
                notificationRepository.findByMemberIdOrderByCreatedAtDescIdDesc(memberId, PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 50))),
                NotificationResponse::from);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long memberId) {
        return notificationRepository.countByMemberIdAndReadAtIsNull(memberId);
    }

    public void markRead(Long memberId, Long notificationId) {
        notificationRepository.findByIdAndMemberId(notificationId, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOTIFICATION_NOT_FOUND))
                .markRead(LocalDateTime.now(clock));
    }

    public int markAllRead(Long memberId) {
        return notificationRepository.markAllRead(memberId, LocalDateTime.now(clock));
    }

    @EventListener
    public void on(StudyJoined e) {
        save(e.leaderId(), NotificationType.STUDY_JOINED,
                "'" + e.studyName() + "'에 새 멤버가 들어왔어요",
                e.joinerNickname() + "님이 가입했어요. 환영 인사를 남겨보세요!",
                "/studies/" + e.studyId());
    }

    /** 새 글: 작성자를 뺀 스터디원 전원에게 */
    @EventListener
    public void on(PostCreated e) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Notification> notifications = studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(e.studyId()).stream()
                .map(sm -> sm.getMember().getId())
                .filter(id -> !id.equals(e.authorId()))
                .map(id -> new Notification(id, NotificationType.NEW_POST,
                        "[" + e.studyName() + "] 새 글: " + e.title(),
                        e.authorNickname() + "님이 글을 올렸어요.",
                        "/posts/" + e.postId(), now))
                .toList();
        store(notifications);
    }

    /** 문제집 공유: 공유한 사람을 뺀 스터디원 전원에게 */
    @EventListener
    public void on(QuizShared e) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Notification> notifications = studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(e.studyId()).stream()
                .map(sm -> sm.getMember().getId())
                .filter(id -> !id.equals(e.sharerId()))
                .map(id -> new Notification(id, NotificationType.QUIZ_SHARED,
                        "[" + e.studyName() + "] 함께 풀 문제집: " + e.quizTitle(),
                        e.sharerNickname() + "님이 " + e.questionCount() + "문제를 공유했어요. 첫 도전 점수로 순위가 매겨져요!",
                        "/quizzes/" + e.quizId() + "?study=" + e.studyId(), now))
                .toList();
        store(notifications);
    }

    /** 함께 집중 시작: 시작한 사람과 이미 방에 있는 사람을 뺀 스터디원에게 */
    @EventListener
    public void on(TogetherStarted e) {
        LocalDateTime now = LocalDateTime.now(clock);
        String plan = e.rounds() > 1 ? e.focusMinutes() + "분 × " + e.rounds() + "라운드" : e.focusMinutes() + "분";
        List<Notification> notifications = studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(e.studyId()).stream()
                .map(sm -> sm.getMember().getId())
                .filter(id -> !id.equals(e.hostId()) && !e.alreadyHere().contains(id))
                .map(id -> new Notification(id, NotificationType.TOGETHER, "[" + e.studyName() + "] 함께 집중 시작 ⏱",
                        e.hostNickname() + "님이 " + plan + " 집중을 시작했어요. 지금 들어오면 같이 해요!",
                        "/studies/" + e.studyId() + "/together", now))
                .toList();
        store(notifications);
    }

    @EventListener
    public void on(BadgeEarned e) {
        save(e.memberId(), NotificationType.BADGE, e.emoji() + " 새 배지: " + e.name(), e.description(), "/game");
    }

    /** 챌린지: 만든 사람을 뺀 스터디원 전원에게 */
    @EventListener
    public void on(ChallengeStarted e) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Notification> notifications = studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(e.studyId()).stream()
                .map(sm -> sm.getMember().getId())
                .filter(id -> !id.equals(e.creatorId()))
                .map(id -> new Notification(id, NotificationType.CHALLENGE, "[" + e.studyName() + "] 챌린지: " + e.title(),
                        e.creatorNickname() + "님이 시작했어요 — " + e.days() + "일 동안 " + e.goal(), "/studies/" + e.studyId() + "?tab=challenges", now))
                .toList();
        store(notifications);
    }

    @EventListener
    public void on(SystemAlert e) {
        save(e.memberId(), NotificationType.SYSTEM_ALERT, e.title(), e.body(), "/admin");
    }

    @EventListener
    public void on(WeeklyReportReady e) {
        save(e.memberId(), NotificationType.WEEKLY_REPORT, e.title(), e.body(), "/report");
    }

    @EventListener
    public void on(GoalAchieved e) {
        save(e.memberId(), NotificationType.GOAL_ACHIEVED,
                "오늘 목표 " + e.goalMinutes() + "분 달성! 🎉",
                "꾸준함이 실력이 돼요. 내일도 함께해요.",
                "/");
        if (STREAK_MILESTONES.contains(e.streakDays())) {
            save(e.memberId(), NotificationType.STREAK,
                    e.streakDays() + "일 연속 공부 중 🔥",
                    "대단해요! 연속 기록을 이어가 보세요.",
                    "/");
        }
    }

    @Scheduled(cron = "0 20 4 * * *", zone = "Asia/Seoul")
    public void deleteOld() {
        int deleted = notificationRepository.deleteOlderThan(LocalDateTime.now(clock).minusDays(RETENTION_DAYS));
        log.info("{}일 지난 알림 {}건 삭제", RETENTION_DAYS, deleted);
    }

    private static final ExecutorService mailExecutor = Executors.newVirtualThreadPerTaskExecutor();

    /** 소셜 가입의 자리표시 주소(…@social.studyon)로는 메일을 보내지 않는다 */
    @EventListener
    public void on(SecurityNotice e) {
        save(e.memberId(), NotificationType.SECURITY, e.title(), e.body(), "/my/profile#security");
        if (e.email() != null && !e.email().endsWith("@social.studyon")) {
            // 메일 서버가 느려도 로그인·토큰 갱신 응답을 붙잡지 않게 따로 보낸다
            String text = e.body() + "\n\n본인이 아니라면 바로 비밀번호를 바꾸고, 내 정보 > 보안에서 모르는 기기를 로그아웃해 주세요.";
            mailExecutor.execute(() -> mailService.send(e.email(), "[StudyOn] " + e.title(), text));
        }
    }

    private void save(Long memberId, NotificationType type, String title, String body, String link) {
        store(List.of(new Notification(memberId, type, title, body, link, LocalDateTime.now(clock))));
    }

    /** 앱 안 알림으로 저장하고, 푸시를 켠 기기에도 보낸다 (커밋 뒤에) */
    private void store(List<Notification> notifications) {
        notificationRepository.saveAll(notifications);
        Map<Long, PushMessage> push = new HashMap<>();
        for (Notification n : notifications) {
            push.put(n.getMemberId(), new PushMessage(n.getTitle(), n.getBody(), n.getLink(), n.getType().name()));
        }
        pushService.sendAfterCommit(push);
    }
}
