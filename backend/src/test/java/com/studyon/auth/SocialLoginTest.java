package com.studyon.auth;

import com.studyon.auth.oauth.SocialLoginService;
import com.studyon.auth.oauth.SocialLoginService.SocialProfile;
import com.studyon.member.domain.AuthProvider;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SocialLoginTest extends IntegrationTest {

    @Autowired
    SocialLoginService socialLoginService;

    @Autowired
    MemberRepository memberRepository;

    @Test
    @DisplayName("키가 설정되지 않으면 소셜 로그인 목록이 비어 있다")
    void noProvidersWithoutKeys() throws Exception {
        mockMvc.perform(get("/api/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("처음 소셜 로그인하면 가입되고, 다시 로그인하면 같은 회원")
    void signupThenLogin() {
        SocialProfile kakao = new SocialProfile(AuthProvider.KAKAO, "123456789", null, false, "카카오유저");
        Long first = socialLoginService.loginOrSignup(kakao);
        Long second = socialLoginService.loginOrSignup(kakao);

        assertThat(second).isEqualTo(first);
        Member member = memberRepository.findById(first).orElseThrow();
        assertThat(member.getProvider()).isEqualTo(AuthProvider.KAKAO);
        assertThat(member.getEmail()).isEqualTo("kakao_123456789@social.studyon");
        assertThat(member.getNickname()).isEqualTo("카카오유저");
        // 소셜 가입은 아직 약관에 동의하지 않은 상태 → 프론트가 동의 화면으로 보낸다
        assertThat(member.hasAgreedTerms(com.studyon.member.domain.Terms.CURRENT_VERSION)).isFalse();
    }

    @Test
    @DisplayName("Google 이 인증한 이메일이 기존 계정과 같으면 그 계정에 연결한다")
    void linkVerifiedEmail() throws Exception {
        signup("linked@test.com", "기존회원");
        Long existingId = memberRepository.findByEmail("linked@test.com").orElseThrow().getId();

        Long socialId = socialLoginService.loginOrSignup(
                new SocialProfile(AuthProvider.GOOGLE, "google-sub-1", "Linked@Test.com", true, "구글이름"));

        assertThat(socialId).isEqualTo(existingId);
    }

    @Test
    @DisplayName("인증되지 않은 이메일로는 기존 계정에 연결하지 않는다 (계정 탈취 방지)")
    void doNotLinkUnverifiedEmail() throws Exception {
        signup("victim@test.com", "피해자");
        Long victimId = memberRepository.findByEmail("victim@test.com").orElseThrow().getId();

        Long socialId = socialLoginService.loginOrSignup(
                new SocialProfile(AuthProvider.GOOGLE, "google-sub-2", "victim@test.com", false, "공격자"));

        assertThat(socialId).isNotEqualTo(victimId);
        assertThat(memberRepository.findById(socialId).orElseThrow().getEmail()).endsWith("@social.studyon");
    }
}
