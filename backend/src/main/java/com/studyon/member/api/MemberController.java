package com.studyon.member.api;

import com.studyon.global.security.LoginMember;
import com.studyon.member.dto.MemberDtos.ChangePasswordRequest;
import com.studyon.member.dto.MemberDtos.ConsentRequest;
import com.studyon.member.dto.MemberDtos.MemberResponse;
import com.studyon.member.dto.MemberDtos.UpdateGoalRequest;
import com.studyon.member.dto.MemberDtos.UpdateProfileRequest;
import com.studyon.member.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Member", description = "내 정보")
@RestController
@RequestMapping("/api/members/me")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    @Operation(summary = "내 정보")
    @GetMapping
    public MemberResponse me(@LoginMember Long memberId) {
        return memberService.me(memberId);
    }

    @Operation(summary = "프로필 수정 (닉네임, 관심사)")
    @PatchMapping
    public MemberResponse updateProfile(@LoginMember Long memberId, @Valid @RequestBody UpdateProfileRequest request) {
        return memberService.updateProfile(memberId, request);
    }

    @Operation(summary = "약관 동의 (소셜 가입자 또는 약관 변경 시)")
    @PostMapping("/consent")
    public MemberResponse consent(@LoginMember Long memberId, @Valid @RequestBody ConsentRequest request) {
        return memberService.consent(memberId, request);
    }

    @Operation(summary = "하루 목표 집중 시간 변경 (분)")
    @PatchMapping("/goal")
    public MemberResponse updateGoal(@LoginMember Long memberId, @Valid @RequestBody UpdateGoalRequest request) {
        return memberService.updateGoal(memberId, request);
    }

    @Operation(summary = "비밀번호 변경", description = "변경하면 다른 기기의 로그인이 모두 해제된다.")
    @PatchMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@LoginMember Long memberId, @Valid @RequestBody ChangePasswordRequest request) {
        memberService.changePassword(memberId, request);
    }

    @Operation(summary = "회원 탈퇴")
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@LoginMember Long memberId) {
        memberService.withdraw(memberId);
    }
}
