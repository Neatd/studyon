package com.studyon.auth.security;

import com.studyon.auth.service.SecureTokens;
import com.studyon.member.domain.Member;
import com.studyon.notification.service.NotificationEvents.SecurityNotice;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 처음 보는 기기 종류("Chrome · Windows")로 로그인하면 알림·메일. 가입 후 첫 로그인은 알리지 않는다 (아는 기기가 아직 없음).
 * 브라우저·OS 단위라 같은 종류의 다른 컴퓨터는 구분하지 못하지만, 알림이 너무 잦으면 무시하게 되므로 이 정도로 둔다.
 */
@Component
@RequiredArgsConstructor
public class NewDeviceCheck {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("M월 d일 HH:mm");

    private final KnownDeviceRepository knownDeviceRepository;
    private final ApplicationEventPublisher events;

    public void check(Member member, ClientInfo client, LocalDateTime now) {
        String hash = SecureTokens.sha256(client.device());
        knownDeviceRepository.findByMemberIdAndDeviceHash(member.getId(), hash).ifPresentOrElse(
                known -> known.seen(now),
                () -> {
                    boolean firstEver = !knownDeviceRepository.existsByMemberId(member.getId());
                    knownDeviceRepository.save(new KnownDevice(member.getId(), hash, client.device(), now));
                    if (!firstEver) {
                        String where = DeviceLabel.maskIp(client.ip());
                        events.publishEvent(new SecurityNotice(member.getId(), member.getEmail(), "새 기기에서 로그인했어요",
                                client.device() + (where == null ? "" : " (" + where + ")") + " · " + now.format(WHEN)));
                    }
                });
    }
}
