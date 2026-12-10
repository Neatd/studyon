package com.studyon.support;

import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 통합 테스트 공통 설정: 실제 스프링 컨텍스트 + H2 + Flyway 마이그레이션 + MockMvc
 * 각 테스트는 트랜잭션 안에서 실행되고 끝나면 롤백된다.
 * "오늘" 경계가 테스트 실행 시각과 멀도록 한낮 시간대의 Clock 을 쓴다 (MiddayClockConfig).
 */
@SpringBootTest
@Import(MiddayClockConfig.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class IntegrationTest {

    protected static final String PASSWORD = "password1234";

    @Autowired
    protected MockMvc mockMvc;

    protected void signup(String email, String nickname) throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","nickname":"%s","interests":["IT_PROGRAMMING"],"agreeTerms":true,"agreePrivacy":true,"ageOver14":true}
                                """.formatted(email, PASSWORD, nickname)))
                .andExpect(status().isCreated());
    }

    protected MvcResult login(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
    }

    /** 회원가입 + 로그인 후 "Bearer xxx" 형태의 Authorization 헤더 값을 돌려준다 */
    protected String bearerOf(String email, String nickname) throws Exception {
        signup(email, nickname);
        String body = login(email).getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }

    protected Long createStudy(String bearer, String name, int maxMembers) throws Exception {
        String body = mockMvc.perform(post("/api/studies")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","description":"설명","category":"IT_PROGRAMMING","maxMembers":%d}
                                """.formatted(name, maxMembers)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
