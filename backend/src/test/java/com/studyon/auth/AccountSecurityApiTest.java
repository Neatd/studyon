package com.studyon.auth;

import com.jayway.jsonpath.JsonPath;
import com.studyon.auth.security.Totp;
import com.studyon.auth.service.SecureTokens;
import com.studyon.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountSecurityApiTest extends IntegrationTest {

    private static final String MAC_CHROME = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String IPHONE_SAFARI = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1";

    @Autowired
    private Clock clock;
    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager em;

    /** 서버가 이미 인정한 시간 칸보다 뒤의 코드 (같은 코드 재사용은 막히므로) */
    private long lastStep = Long.MIN_VALUE;

    private String nextCode(String secret) {
        long step = Math.max(Totp.step(clock.instant()), lastStep + 1);
        lastStep = step;
        return Totp.code(secret, step);
    }

    @Test
    void 이단계_인증을_켜면_비밀번호_다음에_인증_앱_코드나_복구_코드로_로그인한다() throws Exception {
        String bearer = bearerOf("tfa@studyon.dev", "이단계");
        mockMvc.perform(get("/api/me/security/2fa").header("Authorization", bearer))
                .andExpect(jsonPath("$.enabled").value(false));

        // 켜기: 코드 확인 전에는 아직 꺼져 있다
        mockMvc.perform(post("/api/me/security/2fa/enable").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"123456\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TWO_FACTOR_SETUP_REQUIRED"));
        String setup = mockMvc.perform(post("/api/me/security/2fa/setup").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otpauthUri").value(org.hamcrest.Matchers.startsWith("otpauth://totp/StudyOn:tfa%40studyon.dev?secret=")))
                .andReturn().getResponse().getContentAsString();
        String secret = JsonPath.read(setup, "$.secret");
        mockMvc.perform(post("/api/me/security/2fa/enable").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"000000\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TWO_FACTOR_INVALID_CODE"));
        String usedCode = nextCode(secret);
        String enabled = mockMvc.perform(post("/api/me/security/2fa/enable").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + usedCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codes", hasSize(10)))
                .andReturn().getResponse().getContentAsString();
        List<String> recovery = JsonPath.read(enabled, "$.codes");
        assertThat(recovery.getFirst()).matches("[a-z2-9]{5}-[a-z2-9]{5}");
        mockMvc.perform(get("/api/me/security/2fa").header("Authorization", bearer))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.recoveryCodesLeft").value(10));

        // 로그인: 비밀번호만으로는 토큰·쿠키가 나오지 않는다
        String challenge = challenge("tfa@studyon.dev");
        // 방금 쓴 코드는 다시 못 쓴다 (재사용 방지)
        mockMvc.perform(post("/api/auth/2fa").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challenge\":\"%s\",\"code\":\"%s\"}".formatted(challenge, usedCode)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TWO_FACTOR_INVALID_CODE"));
        mockMvc.perform(post("/api/auth/2fa").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challenge\":\"%s\",\"code\":\"%s\"}".formatted(challenge, nextCode(secret))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(cookie().exists("refresh_token"));
        // 한 번 쓴 challenge 는 끝
        mockMvc.perform(post("/api/auth/2fa").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challenge\":\"%s\",\"code\":\"%s\"}".formatted(challenge, nextCode(secret))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TWO_FACTOR_CHALLENGE_EXPIRED"));

        // 복구 코드는 한 번만 (대시·대문자 상관없이)
        String c2 = challenge("tfa@studyon.dev");
        mockMvc.perform(post("/api/auth/2fa").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challenge\":\"%s\",\"code\":\"%s\"}".formatted(c2, recovery.getFirst().toUpperCase())))
                .andExpect(status().isOk());
        String c3 = challenge("tfa@studyon.dev");
        mockMvc.perform(post("/api/auth/2fa").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challenge\":\"%s\",\"code\":\"%s\"}".formatted(c3, recovery.getFirst())))
                .andExpect(status().isBadRequest());

        // 5번 틀리면 처음부터
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/auth/2fa").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"challenge\":\"%s\",\"code\":\"000000\"}".formatted(c3)))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/auth/2fa").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"challenge\":\"%s\",\"code\":\"%s\"}".formatted(c3, nextCode(secret))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TWO_FACTOR_CHALLENGE_EXPIRED"));

        // 끄면 다시 비밀번호만으로
        mockMvc.perform(post("/api/me/security/2fa/disable").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + recovery.get(1) + "\"}"))
                .andExpect(status().isNoContent());
        login("tfa@studyon.dev");
        mockMvc.perform(get("/api/notifications").header("Authorization", bearer))
                .andExpect(jsonPath("$.content[*].title", hasItem("2단계 인증을 켰어요 🔐")))
                .andExpect(jsonPath("$.content[*].title", hasItem("2단계 인증을 껐어요")));
    }

    @Test
    void 로그인한_기기를_보고_다른_기기를_로그아웃시키면_그_기기의_토큰은_바로_막힌다() throws Exception {
        signup("sessions@studyon.dev", "기기");
        MvcResult mac = loginWith("sessions@studyon.dev", MAC_CHROME);
        MvcResult phone = loginWith("sessions@studyon.dev", IPHONE_SAFARI);
        String macBearer = bearer(mac);
        String phoneBearer = bearer(phone);

        String list = mockMvc.perform(get("/api/me/security/sessions").header("Authorization", macBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].current").value(true))
                .andExpect(jsonPath("$[0].device").value("Chrome · macOS"))
                .andExpect(jsonPath("$[1].device").value("Safari · iPhone"))
                .andExpect(jsonPath("$[1].ip").value("127.0.*.*"))
                .andReturn().getResponse().getContentAsString();
        String phoneSession = JsonPath.read(list, "$[1].id");

        // 처음 보는 기기(두 번째 로그인)부터 알림
        mockMvc.perform(get("/api/notifications").header("Authorization", macBearer))
                .andExpect(jsonPath("$.content[*].title", hasItem("새 기기에서 로그인했어요")));

        mockMvc.perform(delete("/api/me/security/sessions/" + phoneSession).header("Authorization", macBearer))
                .andExpect(status().isNoContent());
        // 휴대폰: Access Token 이 만료 전이어도 바로 401, 갱신도 실패
        mockMvc.perform(get("/api/notifications").header("Authorization", phoneBearer))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh").cookie(phone.getResponse().getCookie("refresh_token")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/security/sessions").header("Authorization", macBearer))
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(delete("/api/me/security/sessions/" + phoneSession).header("Authorization", macBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));

        // 토큰을 갱신해도 같은 기기로 남는다
        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh").cookie(mac.getResponse().getCookie("refresh_token")))
                .andExpect(status().isOk()).andReturn();
        mockMvc.perform(get("/api/me/security/sessions").header("Authorization", bearer(refreshed)))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].current").value(true));
    }

    @Test
    void 이미_쓴_갱신_토큰이_1분_뒤에_다시_쓰이면_탈취로_보고_그_기기를_로그아웃시킨다() throws Exception {
        signup("reuse@studyon.dev", "재사용");
        MvcResult first = loginWith("reuse@studyon.dev", MAC_CHROME);
        Cookie old = first.getResponse().getCookie("refresh_token");
        MvcResult second = mockMvc.perform(post("/api/auth/refresh").cookie(old)).andExpect(status().isOk()).andReturn();
        Cookie current = second.getResponse().getCookie("refresh_token");

        // 1분 안(여러 탭이 동시에 갱신)에는 거절만 하고 기기는 그대로
        mockMvc.perform(post("/api/auth/refresh").cookie(old)).andExpect(status().isUnauthorized());
        MvcResult third = mockMvc.perform(post("/api/auth/refresh").cookie(current)).andExpect(status().isOk()).andReturn();
        Cookie latest = third.getResponse().getCookie("refresh_token");

        // 옛 토큰을 쓴 지 2분이 지난 것으로 바꾸고 다시 쓰면 → 그 기기 전체 로그아웃 + 알림
        // (테스트는 요청들이 한 영속성 컨텍스트를 같이 쓰므로, 먼저 DB 에 내보내고 SQL 로 바꾼 뒤 캐시를 비운다)
        em.flush();
        jdbc.update("update refresh_tokens set rotated_at = dateadd('MINUTE', -2, rotated_at) where token_hash = ?",
                SecureTokens.sha256(old.getValue()));
        em.clear();
        mockMvc.perform(post("/api/auth/refresh").cookie(old)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh").cookie(latest)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notifications").header("Authorization", bearer(loginWith("reuse@studyon.dev", MAC_CHROME))))
                .andExpect(jsonPath("$.content[*].title", hasItem("로그인이 끊겼어요: 이미 쓴 인증 토큰이 다시 쓰였어요")))
                .andExpect(jsonPath("$.content[*].title", not(hasItem("새 기기에서 로그인했어요"))));
    }

    private MvcResult loginWith(String email, String userAgent) throws Exception {
        return mockMvc.perform(post("/api/auth/login").header("User-Agent", userAgent).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn();
    }

    private String challenge(String email) throws Exception {
        String body = login(email).getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).doesNotContain("accessToken");
        assertThat((Boolean) JsonPath.read(body, "$.twoFactorRequired")).isTrue();
        return JsonPath.read(body, "$.challenge");
    }

    private static String bearer(MvcResult result) throws Exception {
        return "Bearer " + JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }
}
