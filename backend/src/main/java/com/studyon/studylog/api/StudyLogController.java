package com.studyon.studylog.api;

import com.studyon.global.common.PageResponse;
import com.studyon.global.common.Pages;
import com.studyon.global.security.LoginMember;
import com.studyon.studylog.dto.StudyLogDtos.CreateStudyLogRequest;
import com.studyon.studylog.dto.StudyLogDtos.GoalStatus;
import com.studyon.studylog.dto.StudyLogDtos.RankingPeriod;
import com.studyon.studylog.dto.StudyLogDtos.RankingResponse;
import com.studyon.studylog.dto.StudyLogDtos.StudyLogResponse;
import com.studyon.studylog.dto.StudyLogDtos.StudyLogSummary;
import com.studyon.studylog.service.StudyLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "StudyLog", description = "학습 기록 / 통계 / 랭킹")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class StudyLogController {

    private final StudyLogService studyLogService;

    @Operation(summary = "학습 기록 저장 (집중 세션 종료 시)")
    @PostMapping("/study-logs")
    @ResponseStatus(HttpStatus.CREATED)
    public StudyLogResponse record(@LoginMember Long memberId, @Valid @RequestBody CreateStudyLogRequest request) {
        return studyLogService.record(memberId, request);
    }

    @Operation(summary = "내 학습 기록 목록")
    @GetMapping("/study-logs/me")
    public PageResponse<StudyLogResponse> myLogs(@LoginMember Long memberId,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "10") int size) {
        return studyLogService.myLogs(memberId, Pages.newestFirst(page, size, "startedAt"));
    }

    @Operation(summary = "내 학습 요약 (오늘 + 최근 7일)")
    @GetMapping("/study-logs/me/summary")
    public StudyLogSummary summary(@LoginMember Long memberId) {
        return studyLogService.summary(memberId);
    }

    @Operation(summary = "학습 목표 달성률 · 연속 학습일 · 최근 12주 잔디")
    @GetMapping("/study-logs/me/goal-status")
    public GoalStatus goalStatus(@LoginMember Long memberId) {
        return studyLogService.goalStatus(memberId);
    }

    @Operation(summary = "회원 집중 시간 랭킹", description = "period: DAY | WEEK | MONTH")
    @GetMapping("/rankings/members")
    public List<RankingResponse> memberRanking(@RequestParam(defaultValue = "WEEK") RankingPeriod period,
                                               @RequestParam(defaultValue = "10") int limit) {
        return studyLogService.memberRanking(period, limit);
    }

    @Operation(summary = "스터디 집중 시간 랭킹", description = "period: DAY | WEEK | MONTH")
    @GetMapping("/rankings/studies")
    public List<RankingResponse> studyRanking(@RequestParam(defaultValue = "WEEK") RankingPeriod period,
                                              @RequestParam(defaultValue = "10") int limit) {
        return studyLogService.studyRanking(period, limit);
    }
}
