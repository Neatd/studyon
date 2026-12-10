package com.studyon.study.board;

import com.studyon.global.security.LoginMember;
import com.studyon.study.board.StudyBoardService.StudyBoard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Study", description = "스터디")
@RestController
@RequiredArgsConstructor
public class StudyBoardController {

    private final StudyBoardService studyBoardService;

    public record WeeklyGoalRequest(Integer minutes) {
    }

    @Operation(summary = "스터디 진행 현황 (스터디원)", description = "이번 주 멤버별 공부 시간, 주간 목표 달성률, 지금 공부 중인지")
    @GetMapping("/api/studies/{studyId}/board")
    public StudyBoard board(@PathVariable Long studyId, @LoginMember Long memberId) {
        return studyBoardService.board(studyId, memberId);
    }

    @Operation(summary = "주간 목표 설정 (스터디장)", description = "멤버 1인당 주간 목표(분, 60~4200). null 이면 해제")
    @PutMapping("/api/studies/{studyId}/weekly-goal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void weeklyGoal(@PathVariable Long studyId, @LoginMember Long memberId, @RequestBody WeeklyGoalRequest request) {
        studyBoardService.changeWeeklyGoal(studyId, memberId, request.minutes());
    }
}
