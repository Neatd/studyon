package com.studyon.study.api;

import com.studyon.global.common.PageResponse;
import com.studyon.global.common.Pages;
import com.studyon.global.security.LoginMember;
import com.studyon.member.domain.Category;
import com.studyon.study.dto.StudyDtos.CategoryResponse;
import com.studyon.study.dto.StudyDtos.InviteCodeResponse;
import com.studyon.study.dto.StudyDtos.RecommendedStudy;
import com.studyon.study.dto.StudyDtos.StudyDetail;
import com.studyon.study.dto.StudyDtos.StudyMemberResponse;
import com.studyon.study.dto.StudyDtos.StudyRequest;
import com.studyon.study.dto.StudyDtos.StudySummary;
import com.studyon.study.service.StudyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

/**
 * REST 규칙에 맞춘 스터디 API
 * (기존: GET /study/join/{id} 처럼 GET 으로 데이터를 변경 → POST /api/studies/{id}/members 로 변경)
 */
@Tag(name = "Study", description = "스터디 개설 / 검색 / 가입")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class StudyController {

    private final StudyService studyService;

    @Operation(summary = "카테고리 목록")
    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return Arrays.stream(Category.values()).map(CategoryResponse::from).toList();
    }

    @Operation(summary = "스터디 검색", description = "category, keyword 는 선택. 최신순.")
    @GetMapping("/studies")
    public PageResponse<StudySummary> search(@RequestParam(required = false) Category category,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "12") int size) {
        return studyService.search(category, keyword, Pages.newestFirst(page, size, "createdAt"));
    }

    @Operation(summary = "가입 가능한 스터디 (내가 가입하지 않았고 정원이 남은 스터디)")
    @GetMapping("/studies/recruiting")
    public PageResponse<StudySummary> recruiting(@LoginMember Long memberId,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "8") int size) {
        return studyService.recruiting(memberId, Pages.newestFirst(page, size, "createdAt"));
    }

    @Operation(summary = "내 스터디")
    @Operation(summary = "추천 스터디", description = "관심 분야 + 최근 7일 스터디원 집중 시간으로 점수를 매기고, 추천 이유를 함께 준다")
    @GetMapping("/studies/recommended")
    public List<RecommendedStudy> recommended(@LoginMember Long memberId, @RequestParam(defaultValue = "6") int size) {
        return studyService.recommended(memberId, size);
    }

    @Operation(summary = "초대 코드 조회 (스터디원)", description = "없으면 새로 만든다. 프론트 링크: /invite/{code}")
    @PostMapping("/studies/{studyId}/invite-code")
    public InviteCodeResponse inviteCode(@PathVariable Long studyId, @LoginMember Long memberId) {
        return studyService.inviteCode(studyId, memberId);
    }

    @Operation(summary = "초대 코드 새로 만들기 (스터디장)", description = "예전 링크는 더 이상 쓸 수 없다")
    @PostMapping("/studies/{studyId}/invite-code/regenerate")
    public InviteCodeResponse regenerateInviteCode(@PathVariable Long studyId, @LoginMember Long memberId) {
        return studyService.regenerateInviteCode(studyId, memberId);
    }

    @Operation(summary = "초대 링크로 스터디 미리보기", description = "로그인하지 않아도 볼 수 있다")
    @GetMapping("/invites/{code}")
    public StudySummary invite(@PathVariable String code) {
        return studyService.findByInviteCode(code);
    }

    @Operation(summary = "초대 링크로 가입")
    @PostMapping("/invites/{code}/join")
    @ResponseStatus(HttpStatus.CREATED)
    public StudyDetail joinByInvite(@PathVariable String code, @LoginMember Long memberId) {
        return studyService.joinByInviteCode(code, memberId);
    }

    @GetMapping("/studies/me")
    public PageResponse<StudySummary> myStudies(@LoginMember Long memberId,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "12") int size) {
        return studyService.myStudies(memberId, Pages.newestFirst(page, size, "joinedAt"));
    }

    @Operation(summary = "스터디 개설")
    @PostMapping("/studies")
    @ResponseStatus(HttpStatus.CREATED)
    public StudyDetail create(@LoginMember Long memberId, @Valid @RequestBody StudyRequest request) {
        return studyService.create(memberId, request);
    }

    @Operation(summary = "스터디 상세", description = "로그인한 경우 myRole(LEADER/MEMBER/null)을 함께 반환")
    @GetMapping("/studies/{studyId}")
    public StudyDetail detail(@PathVariable Long studyId, @LoginMember(required = false) Long memberId) {
        return studyService.getDetail(studyId, memberId);
    }

    @Operation(summary = "스터디 수정 (스터디장)")
    @PatchMapping("/studies/{studyId}")
    public StudyDetail update(@PathVariable Long studyId,
                              @LoginMember Long memberId,
                              @Valid @RequestBody StudyRequest request) {
        return studyService.update(studyId, memberId, request);
    }

    @Operation(summary = "스터디 삭제 (스터디장)")
    @DeleteMapping("/studies/{studyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long studyId, @LoginMember Long memberId) {
        studyService.delete(studyId, memberId);
    }

    @Operation(summary = "스터디 멤버 목록")
    @GetMapping("/studies/{studyId}/members")
    public List<StudyMemberResponse> members(@PathVariable Long studyId) {
        return studyService.members(studyId);
    }

    @Operation(summary = "스터디 가입")
    @PostMapping("/studies/{studyId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public StudyDetail join(@PathVariable Long studyId, @LoginMember Long memberId) {
        return studyService.join(studyId, memberId);
    }

    @Operation(summary = "스터디 탈퇴")
    @DeleteMapping("/studies/{studyId}/members/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@PathVariable Long studyId, @LoginMember Long memberId) {
        studyService.leave(studyId, memberId);
    }
}
