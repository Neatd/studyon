package com.studyon.report.api;

import com.studyon.global.security.LoginMember;
import com.studyon.report.domain.ReportReason;
import com.studyon.report.domain.ReportTargetType;
import com.studyon.report.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Report", description = "신고")
@RestController
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    public record ReportRequest(
            @NotNull ReportTargetType targetType,
            @NotNull Long targetId,
            @NotNull ReportReason reason,
            @Size(max = 500) String detail
    ) {
    }

    @Operation(summary = "게시글·스터디 신고", description = "같은 대상은 한 번만. 서로 다른 3명이 신고하면 자동으로 숨겨진다")
    @PostMapping("/api/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public void report(@LoginMember Long memberId, @Valid @RequestBody ReportRequest request) {
        reportService.report(memberId, request.targetType(), request.targetId(), request.reason(), request.detail());
    }
}
