package com.studyon.presence;

import com.studyon.global.security.LoginMember;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Presence", description = "지금 공부 중인 사람 수")
@RestController
@RequestMapping("/api/presence")
@RequiredArgsConstructor
public class PresenceController {

    private final PresenceService presenceService;

    public record HeartbeatRequest(@NotNull Boolean studying) {
    }

    public record PresenceResponse(int studyingNow) {
    }

    @Operation(summary = "지금 공부 중인 사람 수", description = "로그인 없이 볼 수 있다 (랜딩 화면)")
    @GetMapping
    public PresenceResponse presence() {
        return new PresenceResponse(presenceService.studyingNow());
    }

    @Operation(summary = "공부 중 heartbeat", description = "집중 타이머가 도는 동안 30초마다. 끝나면 studying=false")
    @PostMapping("/heartbeat")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void heartbeat(@LoginMember Long memberId, @Valid @RequestBody HeartbeatRequest request) {
        presenceService.heartbeat(memberId, request.studying());
    }
}
