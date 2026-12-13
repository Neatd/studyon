package com.studyon.planner;

import com.studyon.global.security.LoginMember;
import com.studyon.planner.PlannerService.PlanView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Planner", description = "AI 학습 플래너 (7일 계획)")
@RestController
@RequestMapping("/api/planner")
@RequiredArgsConstructor
public class PlannerController {

    private final PlannerService plannerService;

    @Operation(summary = "내 학습 계획", description = "아직 없으면 204. 오늘 블록에는 오늘 실제 공부 시간(doneMinutes)")
    @GetMapping
    public ResponseEntity<PlanView> current(@LoginMember Long memberId) {
        return plannerService.current(memberId).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @Operation(summary = "계획 새로 짜기", description = "시험 D-day·최근 과목별 공부 시간·하루 목표·복습 카드로 7일 계획. AI 는 할 일 문구만 다듬는다")
    @PostMapping
    public PlanView generate(@LoginMember Long memberId) {
        return plannerService.generate(memberId);
    }
}
