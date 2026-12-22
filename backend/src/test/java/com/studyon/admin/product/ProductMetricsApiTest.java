package com.studyon.admin.product;

import com.jayway.jsonpath.JsonPath;
import com.studyon.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductMetricsApiTest extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager em;

    @Test
    void 로그인한_요청은_그날의_방문과_성공한_행동만_하루_한_번씩_남기고_운영자가_지표로_본다() throws Exception {
        String bearer = bearerOf("metrics@studyon.dev", "지표");
        long memberId = ((Number) JsonPath.read(mockMvc.perform(get("/api/members/me").header("Authorization", bearer))
                .andReturn().getResponse().getContentAsString(), "$.id")).longValue();

        // 성공한 행동 → 기록, 실패한 행동(검증 오류) → 기록하지 않음, 여러 번 해도 하루 한 줄
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/notebooks").header("Authorization", bearer)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"DB " + i + "\",\"emoji\":\"📗\"}"))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/study-logs").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        List<String> features = jdbc.queryForList(
                "select feature from member_activity where member_id = ? order by feature", String.class, memberId);
        assertThat(features).containsExactly("NOTEBOOK", "VISIT");

        // 운영자만
        mockMvc.perform(get("/api/admin/product").header("Authorization", bearer)).andExpect(status().isForbidden());
        String admin = bearerOf("admin@studyon.dev", "운영자");
        mockMvc.perform(get("/api/admin/product").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overview.dau").value(greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.daily", hasSize(28)))
                .andExpect(jsonPath("$.daily[27].newcomers").value(greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.funnel.steps", hasSize(4)))
                .andExpect(jsonPath("$.cohorts", hasSize(8)))
                .andExpect(jsonPath("$.cohorts[7].size").value(greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.features", hasSize(6)))
                .andExpect(jsonPath("$.features[3].feature").value("NOTEBOOK"))
                .andExpect(jsonPath("$.features[3].members").value(greaterThanOrEqualTo(1)));

        // 탈퇴하면 활동 기록도 함께 사라진다
        mockMvc.perform(delete("/api/members/me").header("Authorization", bearer)).andExpect(status().isNoContent());
        em.flush(); // 테스트는 커밋하지 않으므로, 회원 삭제를 DB 에 내보내야 외래 키 CASCADE 가 실행된다
        assertThat(jdbc.queryForObject("select count(*) from member_activity where member_id = ?", Long.class, memberId)).isZero();
    }
}
