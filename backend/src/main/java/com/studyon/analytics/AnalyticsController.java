package com.studyon.analytics;

import com.studyon.analytics.LearningAnalytics.Report;
import com.studyon.global.security.LoginMember;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Analytics", description = "학습 분석 리포트")
@RestController
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @Operation(summary = "내 학습 분석", description = "최근 28일 시간대·요일·세션 길이·과목·자세 패턴, 5주 추이, 지난주 리포트, 인사이트")
    @GetMapping("/api/analytics/me")
    public Report me(@LoginMember Long memberId) {
        return analyticsService.report(memberId);
    }
}
