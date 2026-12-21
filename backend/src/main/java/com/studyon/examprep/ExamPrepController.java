package com.studyon.examprep;

import com.studyon.examprep.ExamPrepService.LinkRequest;
import com.studyon.examprep.ExamPrepService.MockStarted;
import com.studyon.examprep.ExamPrepService.PrepView;
import com.studyon.global.security.LoginMember;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "시험 대비", description = "시험 범위(AI 노트북)의 개념 숙련도로 시험 날까지 계획과 모의고사를 만든다")
@RestController
@RequestMapping("/api/exams/{examId}")
@RequiredArgsConstructor
public class ExamPrepController {

    private final ExamPrepService examPrepService;

    @Operation(summary = "시험 대비 현황", description = "준비도, 개념별 숙련도, 아직 확인 안 한 개념, 모의고사 점수, 시험 날까지(최대 30일) 날짜별 할 일")
    @GetMapping("/prep")
    public PrepView prep(@LoginMember Long memberId, @PathVariable Long examId) {
        return examPrepService.prep(memberId, examId);
    }

    @Operation(summary = "시험 범위 노트북 고르기")
    @PutMapping("/notebook")
    public PrepView link(@LoginMember Long memberId, @PathVariable Long examId, @Valid @RequestBody LinkRequest request) {
        return examPrepService.link(memberId, examId, request.notebookId());
    }

    @Operation(summary = "모의고사 만들기", description = "15문제, 약한 개념 위주. 오늘 만들고 아직 안 푼 모의고사가 있으면 그것을 돌려준다")
    @PostMapping("/mocks")
    @ResponseStatus(HttpStatus.CREATED)
    public MockStarted startMock(@LoginMember Long memberId, @PathVariable Long examId) {
        return examPrepService.startMock(memberId, examId);
    }
}
