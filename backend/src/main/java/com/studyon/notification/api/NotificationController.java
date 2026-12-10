package com.studyon.notification.api;

import com.studyon.global.common.PageResponse;
import com.studyon.global.security.LoginMember;
import com.studyon.notification.service.NotificationService;
import com.studyon.notification.service.NotificationService.NotificationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "Notification", description = "앱 안 알림")
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @Operation(summary = "내 알림 (최신순)")
    @GetMapping
    public PageResponse<NotificationResponse> list(@LoginMember Long memberId,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return notificationService.list(memberId, page, size);
    }

    @Operation(summary = "안 읽은 알림 수", description = "헤더 배지용. 브라우저가 30초마다 호출")
    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(@LoginMember Long memberId) {
        return Map.of("count", notificationService.unreadCount(memberId));
    }

    @Operation(summary = "알림 읽음 처리")
    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@LoginMember Long memberId, @PathVariable Long id) {
        notificationService.markRead(memberId, id);
    }

    @Operation(summary = "모두 읽음")
    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll(@LoginMember Long memberId) {
        notificationService.markAllRead(memberId);
    }
}
