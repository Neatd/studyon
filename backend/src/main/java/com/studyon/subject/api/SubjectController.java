package com.studyon.subject.api;

import com.studyon.global.security.LoginMember;
import com.studyon.subject.dto.SubjectDtos.ExamRequest;
import com.studyon.subject.dto.SubjectDtos.ExamResponse;
import com.studyon.subject.dto.SubjectDtos.SubjectRequest;
import com.studyon.subject.dto.SubjectDtos.SubjectResponse;
import com.studyon.subject.dto.SubjectDtos.SubjectStats;
import com.studyon.subject.service.SubjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Subject", description = "과목별 공부 기록과 시험 D-day")
@RestController
@RequiredArgsConstructor
public class SubjectController {

    private final SubjectService subjectService;

    @Operation(summary = "내 과목 목록")
    @GetMapping("/api/subjects")
    public List<SubjectResponse> subjects(@LoginMember Long memberId) {
        return subjectService.subjects(memberId);
    }

    @Operation(summary = "과목 추가")
    @PostMapping("/api/subjects")
    @ResponseStatus(HttpStatus.CREATED)
    public SubjectResponse create(@LoginMember Long memberId, @Valid @RequestBody SubjectRequest request) {
        return subjectService.create(memberId, request);
    }

    @Operation(summary = "과목 수정")
    @PutMapping("/api/subjects/{id}")
    public SubjectResponse update(@LoginMember Long memberId, @PathVariable Long id, @Valid @RequestBody SubjectRequest request) {
        return subjectService.update(memberId, id, request);
    }

    @Operation(summary = "과목 삭제", description = "기록은 남고 '과목 없음' 으로 집계된다")
    @DeleteMapping("/api/subjects/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@LoginMember Long memberId, @PathVariable Long id) {
        subjectService.delete(memberId, id);
    }

    @Operation(summary = "최근 N일 과목별 공부 시간")
    @GetMapping("/api/subjects/stats")
    public SubjectStats stats(@LoginMember Long memberId, @RequestParam(defaultValue = "7") int days) {
        return subjectService.stats(memberId, days);
    }

    @Operation(summary = "다가오는 시험 (D-day 순)")
    @GetMapping("/api/exams")
    public List<ExamResponse> exams(@LoginMember Long memberId) {
        return subjectService.upcomingExams(memberId);
    }

    @Operation(summary = "시험 일정 추가")
    @PostMapping("/api/exams")
    @ResponseStatus(HttpStatus.CREATED)
    public ExamResponse createExam(@LoginMember Long memberId, @Valid @RequestBody ExamRequest request) {
        return subjectService.createExam(memberId, request);
    }

    @Operation(summary = "시험 일정 삭제")
    @DeleteMapping("/api/exams/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteExam(@LoginMember Long memberId, @PathVariable Long id) {
        subjectService.deleteExam(memberId, id);
    }
}
