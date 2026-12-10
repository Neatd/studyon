package com.studyon.auth;

import com.studyon.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthApiTest extends IntegrationTest {

    @Test
    @DisplayName("회원가입 → 로그인 → 내 정보 조회, 응답에 비밀번호가 없다")
    void signupLoginMe() throws Exception {
        String bearer = bearerOf("user@test.com", "테스터");

        mockMvc.perform(get("/api/members/me").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("user@test.com"))
                .andExpect(jsonPath("$.nickname").value("테스터"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("같은 이메일로 다시 가입하면 409 DUPLICATE_EMAIL")
    void duplicateEmail() throws Exception {
        signup("dup@test.com", "중복");

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"dup@test.com","password":"password1234","nickname":"중복2","agreeTerms":true,"agreePrivacy":true,"ageOver14":true}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
    }

    @Test
    @DisplayName("입력값 검증 실패 시 400 과 필드별 에러를 돌려준다")
    void validation() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","password":"short","nickname":"a"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @DisplayName("필수 약관에 동의하지 않으면 가입할 수 없다")
    void requiresConsent() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"noagree@test.com","password":"password1234","nickname":"미동의","agreeTerms":true,"agreePrivacy":false,"ageOver14":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("agreePrivacy"));
    }

    @Test
    @DisplayName("가입하면 약관 동의 상태가 기록되고, 소셜 가입자는 동의 API 로 동의한다")
    void consentRecorded() throws Exception {
        String bearer = bearerOf("agree@test.com", "동의함");
        mockMvc.perform(get("/api/members/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.termsAgreed").value(true));

        mockMvc.perform(post("/api/members/me/consent")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"agreeTerms":true,"agreePrivacy":true,"ageOver14":true,"agreeMarketing":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marketingAgreed").value(true));
    }

    @Test
    @DisplayName("비밀번호가 틀리면 401 INVALID_CREDENTIALS")
    void wrongPassword() throws Exception {
        signup("pw@test.com", "비번");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"pw@test.com","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("토큰 없이 보호된 API 를 호출하면 401 AUTH_REQUIRED (기존: 500 NullPointerException)")
    void unauthenticated() throws Exception {
        mockMvc.perform(get("/api/studies/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
    }

    @Test
    @DisplayName("학습 기록(자세 문제 포함)이 있어도 회원 탈퇴가 된다")
    void withdrawWithStudyLogs() throws Exception {
        String bearer = bearerOf("bye@test.com", "탈퇴");
        java.time.Instant end = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        mockMvc.perform(post("/api/study-logs")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startedAt":"%s","endedAt":"%s","focusSeconds":300,"postureWarnings":2,"postureScore":70,"postureIssues":{"HEAD_DOWN":2}}
                                """.formatted(end.minusSeconds(600), end)))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/members/me").header("Authorization", bearer))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bye@test.com\",\"password\":\"password1234\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Refresh Token 은 HttpOnly 쿠키로 오고, 한 번 쓰면 폐기된다 (Rotation)")
    void refreshRotation() throws Exception {
        signup("rt@test.com", "리프레시");
        MvcResult loginResult = login("rt@test.com");
        Cookie first = loginResult.getResponse().getCookie("refresh_token");
        assertThat(first).isNotNull();
        assertThat(first.isHttpOnly()).isTrue();

        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh").cookie(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        Cookie second = refreshed.getResponse().getCookie("refresh_token");
        assertThat(second).isNotNull();
        assertThat(second.getValue()).isNotEqualTo(first.getValue());

        // 이미 사용한 토큰은 재사용 불가
        mockMvc.perform(post("/api/auth/refresh").cookie(first))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        // 로그아웃 후에는 새 토큰도 사용 불가
        mockMvc.perform(post("/api/auth/logout").cookie(second))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/refresh").cookie(second))
                .andExpect(status().isUnauthorized());
    }
}
