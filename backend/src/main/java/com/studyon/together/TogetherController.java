package com.studyon.together;

import com.studyon.global.security.LoginMember;
import com.studyon.together.TogetherService.AwayRequest;
import com.studyon.together.TogetherService.StartRequest;
import com.studyon.together.TogetherService.State;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "함께 집중", description = "스터디원끼리 같은 뽀모도로 타이머를 돌리고 서로의 상태를 실시간으로 본다")
@RestController
@RequestMapping("/api/studies/{studyId}/together")
@RequiredArgsConstructor
public class TogetherController {

    private final TogetherService togetherService;

    @Operation(summary = "지금 상태", description = "진행 중인 타이머(없으면 null)와 방에 들어와 있는 사람. 시각은 epoch 밀리초")
    @GetMapping
    public State state(@LoginMember Long memberId, @PathVariable Long studyId) {
        return togetherService.state(studyId, memberId);
    }

    @Operation(summary = "방에 들어가기 (SSE)", description = """
            연결하는 순간 방에 들어온 것으로 보고, 끊기면 나간 것으로 본다.
            누가 들어오고/나가고/자리를 비우거나 타이머가 시작·멈추면 `state` 이벤트로 전체 상태가 온다. 25초마다 ping 주석.""")
    @GetMapping("/stream")
    public SseEmitter stream(@LoginMember Long memberId, @PathVariable Long studyId, HttpServletResponse response) {
        SseEmitter emitter = togetherService.connect(studyId, memberId); // 멤버가 아니면 스트림을 열기 전에 403
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache");
        return emitter;
    }

    @Operation(summary = "함께 집중 시작", description = "집중 5~90분, 휴식 1~30분, 1~8라운드. 이미 진행 중이면 409. 방에 없는 스터디원에게 알림(30분에 한 번)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public State start(@LoginMember Long memberId, @PathVariable Long studyId, @Valid @RequestBody StartRequest request) {
        return togetherService.start(studyId, memberId, request);
    }

    @Operation(summary = "멈추기", description = "시작한 사람이나 스터디장만")
    @DeleteMapping
    public State stop(@LoginMember Long memberId, @PathVariable Long studyId) {
        return togetherService.stop(studyId, memberId);
    }

    @Operation(summary = "잠깐 자리 비움 켜기/끄기")
    @PutMapping("/away")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void away(@LoginMember Long memberId, @PathVariable Long studyId, @RequestBody AwayRequest request) {
        togetherService.away(studyId, memberId, request.away());
    }
}
