package com.studyon.push;

import com.studyon.global.security.LoginMember;
import com.studyon.push.PushService.Subscribe;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "Push", description = "웹 푸시 알림 (앱을 닫아도 휴대폰·PC 로 알림)")
@RestController
@RequestMapping("/api/push")
@RequiredArgsConstructor
public class PushController {

    private final PushService pushService;

    public record SubscribeRequest(@NotBlank @Size(max = 600) String endpoint, @NotBlank @Size(max = 200) String p256dh,
                                   @NotBlank @Size(max = 100) String auth) {
    }

    public record EndpointRequest(@NotBlank @Size(max = 600) String endpoint) {
    }

    public record PushConfig(String publicKey, int devices) {
    }

    public record TestResult(int delivered) {
    }

    @Operation(summary = "푸시 설정", description = "브라우저가 구독할 때 쓸 VAPID 공개키와 내 구독 기기 수")
    @GetMapping("/config")
    public PushConfig config(@LoginMember Long memberId) {
        return new PushConfig(pushService.publicKey(), pushService.deviceCount(memberId));
    }

    @Operation(summary = "이 브라우저 구독", description = "실제 브라우저 푸시 서비스(FCM·Mozilla·Apple·Windows) 주소만 받는다")
    @PostMapping("/subscriptions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void subscribe(@LoginMember Long memberId, @Valid @RequestBody SubscribeRequest request) {
        pushService.subscribe(memberId, new Subscribe(request.endpoint(), request.p256dh(), request.auth()));
    }

    @Operation(summary = "이 브라우저 구독 해제")
    @PostMapping("/subscriptions/remove")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(@LoginMember Long memberId, @Valid @RequestBody EndpointRequest request) {
        pushService.unsubscribe(memberId, request.endpoint());
    }

    @Operation(summary = "테스트 알림 보내기", description = "내 모든 기기로. 받은 기기 수를 돌려준다")
    @PostMapping("/test")
    public TestResult test(@LoginMember Long memberId) {
        return new TestResult(pushService.sendNow(Map.of(memberId,
                new PushMessage("StudyOn 알림이 잘 와요 👋", "공부할 시간·연속 기록·스터디 소식을 알려드릴게요.", "/", "test"))));
    }
}
