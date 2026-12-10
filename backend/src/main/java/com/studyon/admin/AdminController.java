package com.studyon.admin;

import com.studyon.admin.AdminService.ReportItem;
import com.studyon.admin.AdminService.ResolveAction;
import com.studyon.admin.AdminService.Stats;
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

    public record ResolveRequest(@NotNull ResolveAction action) {
    }

    @Operation(summary = "운영자인지 확인", description = "프론트가 관리자 메뉴를 보여줄지 정할 때 사용")
    @GetMapping("/me")
    public Map<String, Boolean> me(@LoginMember Long memberId) {
        return Map.of("admin", adminPolicy.isAdmin(memberId));
    }

    @Operation(summary = "핵심 지표", description = "누적 수, 주간 활성(로그인), 최근 14일 가입·공부한 사람·집중 시간·자세 점수")
    @GetMapping("/stats")
    public Stats stats(@LoginMember Long memberId) {
        adminPolicy.requireAdmin(memberId);
        return adminService.stats();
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
