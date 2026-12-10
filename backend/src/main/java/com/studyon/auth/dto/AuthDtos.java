package com.studyon.auth.dto;

import com.studyon.member.domain.Category;
import com.studyon.member.dto.MemberDtos.MemberResponse;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Set;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record SignupRequest(
            @NotBlank @Email @Size(max = 100) String email,
            @NotBlank @Size(min = 8, max = 64) String password,
            @NotBlank @Size(min = 2, max = 30) String nickname,
            Set<Category> interests
    ) {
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
    public record IssuedTokens(
            TokenResponse body,
            String refreshToken
    ) {
    }
}
