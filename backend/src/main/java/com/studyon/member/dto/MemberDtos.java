package com.studyon.member.dto;

import com.studyon.member.domain.AuthProvider;
import com.studyon.member.domain.Category;
import com.studyon.member.domain.Member;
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
            AuthProvider provider
    ) {
        public static MemberResponse from(Member member) {
            return new MemberResponse(member.getId(), member.getEmail(), member.getNickname(),
                    Set.copyOf(member.getInterests()), member.getDailyGoalMinutes(), member.getProvider());
        }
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
