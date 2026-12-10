package com.studyon.coach.api;

import com.studyon.coach.service.CoachService;
import com.studyon.coach.service.CoachService.CoachReportResponse;
import com.studyon.global.security.LoginMember;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Coach", description = "AI 학습 코치")
@RestController
@RequestMapping("/api/coach/reports")
@RequiredArgsConstructor
public class CoachController {

    private final CoachService coachService;

    @Operation(summary = "코치 리포트 생성", description = "최근 7일 학습 기록을 분석한다. Gemini 키가 없거나 실패하면 규칙 기반(source=RULE). 하루 생성 횟수 제한 있음.")
    @PostMapping
    public ResponseEntity<CoachReportResponse> generate(@LoginMember Long memberId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(coachService.generate(memberId));
    }

    @Operation(summary = "가장 최근 코치 리포트 (없으면 204)")
    @GetMapping("/latest")
    public ResponseEntity<CoachReportResponse> latest(@LoginMember Long memberId) {
        return coachService.latest(memberId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
