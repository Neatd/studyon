package com.studyon.member.dto;

import com.studyon.member.domain.AuthProvider;
import com.studyon.member.domain.Category;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.Terms;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

/**
 * 회원 관련 요청/응답 DTO 모음 (record 로 불변 객체)
 * 엔티티를 그대로 JSON 으로 내보내지 않는다. (기존 코드는 Member 엔티티를 그대로 반환해서 비밀번호까지 응답에 포함되었음)
 */
public final class MemberDtos {

    private MemberDtos() {
    }

    public record MemberResponse(
            Long id,
            String email,
            String nickname,
            Set<Category> interests,
            int dailyGoalMinutes,
            AuthProvider provider,
            boolean termsAgreed,
            boolean marketingAgreed
    ) {
        public static MemberResponse from(Member member) {
            return new MemberResponse(member.getId(), member.getEmail(), member.getNickname(),
                    Set.copyOf(member.getInterests()), member.getDailyGoalMinutes(), member.getProvider(),
                    member.hasAgreedTerms(Terms.CURRENT_VERSION), member.isMarketingAgreed());
        }
    }

    /** 소셜 로그인 가입자 또는 약관이 바뀐 기존 회원의 동의 */
    public record ConsentRequest(
            @NotNull @AssertTrue(message = "이용약관에 동의해주세요.") Boolean agreeTerms,
            @NotNull @AssertTrue(message = "개인정보 처리방침에 동의해주세요.") Boolean agreePrivacy,
            @NotNull @AssertTrue(message = "만 14세 이상만 가입할 수 있어요.") Boolean ageOver14,
            Boolean agreeMarketing
    ) {
    }

    public record UpdateGoalRequest(
            @NotNull @Min(Member.MIN_DAILY_GOAL_MINUTES) @Max(Member.MAX_DAILY_GOAL_MINUTES) Integer dailyGoalMinutes
    ) {
    }

    public record UpdateProfileRequest(
            @NotBlank @Size(min = 2, max = 30) String nickname,
            Set<Category> interests
    ) {
    }

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 64) String newPassword
    ) {
    }
}
