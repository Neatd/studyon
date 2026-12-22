package com.studyon.auth.dto;

import com.studyon.member.domain.Category;
import com.studyon.member.dto.MemberDtos.MemberResponse;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record SignupRequest(
            @NotBlank @Email @Size(max = 100) String email,
            @NotBlank @Size(min = 8, max = 64) String password,
            @NotBlank @Size(min = 2, max = 30) String nickname,
            Set<Category> interests,
            @NotNull @AssertTrue(message = "이용약관에 동의해주세요.") Boolean agreeTerms,
            @NotNull @AssertTrue(message = "개인정보 처리방침에 동의해주세요.") Boolean agreePrivacy,
            @NotNull @AssertTrue(message = "만 14세 이상만 가입할 수 있어요.") Boolean ageOver14,
            Boolean agreeMarketing
    ) {
        /** 데모/테스트 데이터용: 필수 항목에 모두 동의한 가입 요청 */
        public static SignupRequest agreed(String email, String password, String nickname, Set<Category> interests) {
            return new SignupRequest(email, password, nickname, interests, true, true, true, false);
        }
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {
    }

    /** 응답 바디에는 Access Token 만. Refresh Token 은 HttpOnly 쿠키로 내려간다. */
    public record TokenResponse(
            String accessToken,
            long expiresIn,
            MemberResponse member
    ) {
    }

    /** 서비스 내부 → 컨트롤러 전달용 (refresh 원문은 쿠키로만 사용) */
    /** 비밀번호는 맞았고 2단계 인증 코드가 더 필요할 때의 로그인 응답 (토큰·쿠키 없음) */
    public record TwoFactorChallenge(boolean twoFactorRequired, String challenge, long expiresIn) {
    }

    public record TwoFactorLoginRequest(@NotBlank String challenge, @NotBlank String code) {
    }

    public record IssuedTokens(
            TokenResponse body,
            String refreshToken
    ) {
    }
}
