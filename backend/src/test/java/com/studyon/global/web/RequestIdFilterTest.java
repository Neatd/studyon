package com.studyon.global.web;

import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

class RequestIdFilterTest extends IntegrationTest {

    @Test
    @DisplayName("모든 응답에 X-Request-Id 를 붙이고, 안전한 형식이면 클라이언트 값을 그대로 쓴다")
    void requestId() throws Exception {
        mockMvc.perform(get("/api/categories"))
                .andExpect(header().string(RequestIdFilter.HEADER, matchesPattern("[a-f0-9-]{13}")));

        mockMvc.perform(get("/api/categories").header(RequestIdFilter.HEADER, "trace-12345678"))
                .andExpect(header().string(RequestIdFilter.HEADER, "trace-12345678"));

        // 줄바꿈 등이 섞인 값은 버리고 새로 만든다 (로그 위조 방지)
        mockMvc.perform(get("/api/categories").header(RequestIdFilter.HEADER, "bad\nvalue"))
                .andExpect(header().string(RequestIdFilter.HEADER, matchesPattern("[a-f0-9-]{13}")));
    }
}
