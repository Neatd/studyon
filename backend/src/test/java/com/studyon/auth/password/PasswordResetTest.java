package com.studyon.auth.password;

import com.studyon.global.mail.MailService;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PasswordResetTest extends IntegrationTest {

    private static final Pattern TOKEN = Pattern.compile("reset-password\\?token=([A-Za-z0-9_-]+)");

    @MockitoBean
    MailService mailService;

    @Test
    void 가입하지_않은_이메일도_같은_응답이고_메일은_보내지_않는다() throws Exception {
        forgot("nobody@studyon.dev");
        verify(mailService, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void 메일의_링크로_비밀번호를_바꾸면_새_비밀번호로만_로그인되고_링크는_재사용할_수_없다() throws Exception {
        signup("reset@studyon.dev", "리셋");
        forgot("RESET@studyon.dev"); // 대소문자가 달라도 같은 계정

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mailService).send(eq("reset@studyon.dev"), anyString(), body.capture());
        Matcher matcher = TOKEN.matcher(body.getValue());
        assertThat(matcher.find()).isTrue();
        String token = matcher.group(1);

        reset(token, "newPassword5678").andExpect(status().isNoContent());

        loginWith("reset@studyon.dev", PASSWORD).andExpect(status().isUnauthorized());
        loginWith("reset@studyon.dev", "newPassword5678").andExpect(status().isOk());

        reset(token, "another9999pw")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RESET_TOKEN"));
    }

    @Test
    void 재설정을_요청한_뒤에도_탈퇴할_수_있다() throws Exception {
        signup("bye@studyon.dev", "탈퇴");
        forgot("bye@studyon.dev");
        String body = login("bye@studyon.dev").getResponse().getContentAsString();
        String bearer = "Bearer " + com.jayway.jsonpath.JsonPath.read(body, "$.accessToken");
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/members/me")
                        .header("Authorization", bearer))
                .andExpect(status().isNoContent());
    }

    @Test
    void 잘못된_토큰은_거절된다() throws Exception {
        reset("not-a-real-token", "newPassword5678")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RESET_TOKEN"));
    }

    @Test
    void 한_계정에_한시간_동안_세번까지만_메일을_보낸다() throws Exception {
        signup("spam@studyon.dev", "스팸");
        for (int i = 0; i < PasswordResetService.MAX_REQUESTS_PER_HOUR + 2; i++) {
            forgot("spam@studyon.dev");
        }
        verify(mailService, times(PasswordResetService.MAX_REQUESTS_PER_HOUR))
                .send(eq("spam@studyon.dev"), anyString(), anyString());
    }

    @Test
    void 만료_시각이_지나면_만료로_본다() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 10, 12, 0);
        PasswordResetToken token = new PasswordResetToken(1L, "hash", now.plusMinutes(30), now);
        assertThat(token.isExpired(now.plusMinutes(29))).isFalse();
        assertThat(token.isExpired(now.plusMinutes(30))).isTrue();
    }

    private void forgot(String email) throws Exception {
        mockMvc.perform(post("/api/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\"}".formatted(email)))
                .andExpect(status().isNoContent());
    }

    private org.springframework.test.web.servlet.ResultActions reset(String token, String newPassword) throws Exception {
        return mockMvc.perform(post("/api/auth/password/reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\",\"newPassword\":\"%s\"}".formatted(token, newPassword)));
    }

    private org.springframework.test.web.servlet.ResultActions loginWith(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }
}
