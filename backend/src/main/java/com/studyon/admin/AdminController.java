package com.studyon.admin;

import com.studyon.admin.AdminService.ReportItem;
import com.studyon.admin.AdminService.ResolveAction;
import com.studyon.admin.AdminService.Stats;
import com.studyon.admin.product.ProductMetrics;
import com.studyon.admin.product.ProductMetricsService;
import com.studyon.admin.system.SystemMonitor;
import com.studyon.global.common.PageResponse;
import com.studyon.global.security.AdminPolicy;
import com.studyon.global.security.LoginMember;
import com.studyon.report.domain.ReportStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "Admin", description = "운영자 (ADMIN_EMAILS 로 지정한 회원만)")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminPolicy adminPolicy;
    private final AdminService adminService;
    private final SystemMonitor systemMonitor;
    private final ProductMetricsService productMetricsService;

    public record ResolveRequest(@NotNull ResolveAction action) {
    }

    @Operation(summary = "운영자인지 확인", description = "프론트가 관리자 메뉴를 보여줄지 정할 때 사용")
    @GetMapping("/me")
    public Map<String, Boolean> me(@LoginMember Long memberId) {
        return Map.of("admin", adminPolicy.isAdmin(memberId));
    }

    @Operation(summary = "시스템 상태", description = "최근 minutes 분(60·360·1440)의 1분 단위 요청·오류·응답 시간·자원, 엔드포인트별 집계, 캐시·AI·로그인")
    @GetMapping("/system")
    public SystemMonitor.Snapshot system(@LoginMember Long memberId, @RequestParam(defaultValue = "60") int minutes) {
        adminPolicy.requireAdmin(memberId);
        return systemMonitor.snapshot(Math.max(10, Math.min(SystemMonitor.KEEP_MINUTES, minutes)));
    }

    @Operation(summary = "핵심 지표", description = "누적 수, 주간 활성(로그인), 최근 14일 가입·공부한 사람·집중 시간·자세 점수")
    @GetMapping("/stats")
    public Stats stats(@LoginMember Long memberId) {
        adminPolicy.requireAdmin(memberId);
        return adminService.stats();
    }

    @Operation(summary = "제품 지표", description = "DAU·WAU·MAU, 최근 28일 활성, 가입 퍼널(2주 지난 가입자), 주별 재방문표(8주), 기능별 사용(7일)")
    @GetMapping("/product")
    public ProductMetrics.Report product(@LoginMember Long memberId) {
        adminPolicy.requireAdmin(memberId);
        return productMetricsService.report();
    }

    @Operation(summary = "신고 목록")
    @GetMapping("/reports")
    public PageResponse<ReportItem> reports(@LoginMember Long memberId,
                                            @RequestParam(defaultValue = "OPEN") ReportStatus status,
                                            @RequestParam(defaultValue = "0") int page) {
        adminPolicy.requireAdmin(memberId);
        return adminService.reports(status, page);
    }

    @Operation(summary = "신고 처리", description = "HIDE: 대상 숨김, DISMISS: 문제없음(자동 숨김 해제). 같은 대상의 열린 신고를 함께 처리")
    @PostMapping("/reports/{reportId}/resolve")
    public Map<String, Integer> resolve(@LoginMember Long memberId, @PathVariable Long reportId,
                                        @Valid @RequestBody ResolveRequest request) {
        adminPolicy.requireAdmin(memberId);
        return Map.of("resolved", adminService.resolve(reportId, request.action()));
    }
}
