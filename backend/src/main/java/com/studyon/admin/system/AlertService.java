package com.studyon.admin.system;

import com.studyon.admin.system.AlertState.Change;
import com.studyon.admin.system.AlertState.Kind;
import com.studyon.global.config.AppProperties;
import com.studyon.global.mail.MailService;
import com.studyon.global.security.AdminPolicy;
import com.studyon.member.domain.MemberRepository;
import com.studyon.notification.service.NotificationEvents.SystemAlert;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 1분마다 최근 지표로 장애 규칙을 확인해 운영자(ADMIN_EMAILS)에게 알린다.
 * 앱 안 알림 + 웹 푸시는 항상, 메일은 MAIL_HOST 가 설정돼 있을 때.
 * 별도 모니터링 서버 없이 앱이 스스로 감시하므로, 앱이 완전히 죽은 경우는 못 알린다 → 그건 배포 헬스체크·외부 감시가 맡는다.
 */
@Slf4j
@Service
public class AlertService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final SystemMonitor monitor;
    private final AdminPolicy adminPolicy;
    private final MemberRepository memberRepository;
    private final MailService mailService;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final String adminUrl;
    private final AlertState state = new AlertState();

    public AlertService(SystemMonitor monitor, AdminPolicy adminPolicy, MemberRepository memberRepository, MailService mailService,
                        ApplicationEventPublisher events, Clock clock, AppProperties properties) {
        this.monitor = monitor;
        this.adminPolicy = adminPolicy;
        this.memberRepository = memberRepository;
        this.mailService = mailService;
        this.events = events;
        this.clock = clock;
        String base = properties.mail() == null || properties.mail().baseUrl() == null ? "" : properties.mail().baseUrl();
        this.adminUrl = base + "/admin";
    }

    /** 샘플(매분 0초 무렵)이 쌓인 뒤에 보도록 30초 어긋나게 */
    @Scheduled(fixedRate = 60_000, initialDelay = 90_000)
    public void check() {
        List<Change> changes = state.update(AlertRules.evaluate(monitor.recent(AlertRules.WINDOW), monitor.heapMaxMb()),
                LocalDateTime.now(clock));
        changes.forEach(this::notifyAdmins);
    }

    void notifyAdmins(Change c) {
        String title = switch (c.kind()) {
            case FIRED -> "🚨 " + c.rule().label();
            case STILL_FIRING -> "🚨 계속: " + c.rule().label();
            case RESOLVED -> "✅ 해소: " + c.rule().label();
        };
        String body = c.kind() == Kind.RESOLVED
                ? TIME.format(c.since()) + "부터 " + Duration.between(c.since(), LocalDateTime.now(clock)).toMinutes() + "분 동안 이어졌어요."
                : c.detail() + " (" + TIME.format(c.since()) + "부터)";
        log.warn("system_alert kind={} rule={} detail={}", c.kind(), c.rule(), body);
        for (String email : adminPolicy.emails()) {
            memberRepository.findByEmail(email).ifPresent(m -> events.publishEvent(new SystemAlert(m.getId(), title, body)));
            mailService.send(email, "[StudyOn] " + title, body + "\n\n운영 → 시스템 상태: " + adminUrl);
        }
    }
}
