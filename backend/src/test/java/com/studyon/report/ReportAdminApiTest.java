package com.studyon.report;

import com.jayway.jsonpath.JsonPath;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReportAdminApiTest extends IntegrationTest {

    @Test
    void 글은_한_번만_신고할_수_있고_내_글은_신고할_수_없다() throws Exception {
        String leader = bearerOf("rp-leader@studyon.dev", "글쓴이");
        Long studyId = createStudy(leader, "신고 스터디", 5);
        String member = join(studyId, "rp-member@studyon.dev", "신고자");
        long postId = createPost(leader, studyId, "광고 글");

        report(member, "POST", postId).andExpect(status().isCreated());
        report(member, "POST", postId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_REPORTED"));
        report(leader, "POST", postId)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CANNOT_REPORT_OWN"));
    }

    @Test
    void 서로_다른_3명이_신고하면_스터디가_자동으로_숨겨지고_운영자가_문제없음으로_처리하면_다시_보인다() throws Exception {
        String leader = bearerOf("auto-leader@studyon.dev", "개설자");
        Long studyId = createStudy(leader, "자동숨김 대상", 5);
        for (int i = 1; i <= 3; i++) {
            report(bearerOf("reporter" + i + "@studyon.dev", "신고자" + i), "STUDY", studyId).andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/studies?keyword=자동숨김"))
                .andExpect(jsonPath("$.content", hasSize(0)));
        mockMvc.perform(get("/api/studies/" + studyId)).andExpect(status().isNotFound());
        // 기존 멤버(스터디장)는 계속 볼 수 있다
        mockMvc.perform(get("/api/studies/" + studyId).header("Authorization", leader)).andExpect(status().isOk());

        String admin = bearerOf("admin@studyon.dev", "운영자");
        String body = mockMvc.perform(get("/api/admin/reports").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[0].targetTitle").value("자동숨김 대상"))
                .andExpect(jsonPath("$.content[0].targetHidden").value(true))
                .andExpect(jsonPath("$.content[0].openReportsOnTarget").value(3))
                .andReturn().getResponse().getContentAsString();
        Number reportId = JsonPath.read(body, "$.content[0].id");

        mockMvc.perform(post("/api/admin/reports/" + reportId + "/resolve").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"DISMISS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolved").value(3));

        mockMvc.perform(get("/api/studies?keyword=자동숨김")).andExpect(jsonPath("$.content", hasSize(1)));
        mockMvc.perform(get("/api/admin/reports").header("Authorization", admin))
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    void 운영자가_숨긴_글은_목록과_피드에서_빠지고_작성자만_볼_수_있다() throws Exception {
        String leader = bearerOf("hide-leader@studyon.dev", "작성자");
        Long studyId = createStudy(leader, "숨김 스터디", 5);
        String member = join(studyId, "hide-member@studyon.dev", "멤버님");
        long postId = createPost(leader, studyId, "문제의 글");
        report(member, "POST", postId).andExpect(status().isCreated());

        String admin = bearerOf("admin@studyon.dev", "운영자");
        Number reportId = JsonPath.read(mockMvc.perform(get("/api/admin/reports").header("Authorization", admin))
                .andReturn().getResponse().getContentAsString(), "$.content[0].id");
        mockMvc.perform(post("/api/admin/reports/" + reportId + "/resolve").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"HIDE\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/studies/" + studyId + "/posts").header("Authorization", member))
                .andExpect(jsonPath("$.content", hasSize(0)));
        mockMvc.perform(get("/api/posts/feed").header("Authorization", member))
                .andExpect(jsonPath("$.content", hasSize(0)));
        mockMvc.perform(get("/api/posts/" + postId).header("Authorization", member)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/posts/" + postId).header("Authorization", leader)).andExpect(status().isOk());
        mockMvc.perform(get("/api/studies/" + studyId + "/posts").header("Authorization", leader))
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    void 운영자만_지표를_볼_수_있다() throws Exception {
        String user = bearerOf("normal@studyon.dev", "일반인");
        mockMvc.perform(get("/api/admin/me").header("Authorization", user)).andExpect(jsonPath("$.admin").value(false));
        mockMvc.perform(get("/api/admin/stats").header("Authorization", user)).andExpect(status().isForbidden());

        String admin = bearerOf("admin@studyon.dev", "운영자");
        mockMvc.perform(get("/api/admin/me").header("Authorization", admin)).andExpect(jsonPath("$.admin").value(true));
        mockMvc.perform(get("/api/admin/stats").header("Authorization", admin))
                .andExpect(status().isOk())
                // 동시성 테스트가 커밋한 회원이 있을 수 있어 '이 테스트가 만든 만큼 이상'으로 검증
                .andExpect(jsonPath("$.members").value(greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.weeklyActiveMembers").value(greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.daily", hasSize(14)))
                .andExpect(jsonPath("$.daily[13].signups").value(greaterThanOrEqualTo(2)));
    }

    private String join(Long studyId, String email, String nickname) throws Exception {
        String bearer = bearerOf(email, nickname);
        mockMvc.perform(post("/api/studies/" + studyId + "/members").header("Authorization", bearer))
                .andExpect(status().isCreated());
        return bearer;
    }

    private long createPost(String bearer, Long studyId, String title) throws Exception {
        String body = mockMvc.perform(post("/api/studies/" + studyId + "/posts").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"%s\",\"content\":\"내용\"}".formatted(title)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private org.springframework.test.web.servlet.ResultActions report(String bearer, String type, long targetId) throws Exception {
        return mockMvc.perform(post("/api/reports").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"%s\",\"targetId\":%d,\"reason\":\"SPAM\"}".formatted(type, targetId)));
    }
}
