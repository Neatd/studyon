package com.studyon.study;

import com.jayway.jsonpath.JsonPath;
import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudyInviteApiTest extends IntegrationTest {

    @Test
    void 스터디원이_받은_초대_링크로_비로그인_미리보기와_가입을_할_수_있다() throws Exception {
        String leader = bearerOf("inv-leader@studyon.dev", "초대장");
        Long studyId = createStudy(leader, "초대 스터디", 5);

        String code = inviteCode(leader, studyId);
        // 같은 스터디는 다시 요청해도 같은 코드
        org.assertj.core.api.Assertions.assertThat(inviteCode(leader, studyId)).isEqualTo(code);

        mockMvc.perform(get("/api/invites/" + code.toLowerCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("초대 스터디"));

        String guest = bearerOf("inv-guest@studyon.dev", "손님");
        mockMvc.perform(post("/api/invites/" + code + "/join").header("Authorization", guest))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.myRole").value("MEMBER"))
                .andExpect(jsonPath("$.memberCount").value(2));

        mockMvc.perform(post("/api/invites/" + code + "/join").header("Authorization", guest))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_JOINED"));
    }

    @Test
    void 스터디장이_코드를_새로_만들면_예전_링크는_쓸_수_없고_스터디원이_아니면_코드를_못_받는다() throws Exception {
        String leader = bearerOf("regen-leader@studyon.dev", "리더리더");
        Long studyId = createStudy(leader, "재발급 스터디", 5);
        String old = inviteCode(leader, studyId);

        String fresh = JsonPath.read(mockMvc.perform(post("/api/studies/" + studyId + "/invite-code/regenerate")
                        .header("Authorization", leader))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.code");

        org.assertj.core.api.Assertions.assertThat(fresh).isNotEqualTo(old);
        mockMvc.perform(get("/api/invites/" + old))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVALID_INVITE"));

        String stranger = bearerOf("stranger@studyon.dev", "외부인");
        mockMvc.perform(post("/api/studies/" + studyId + "/invite-code").header("Authorization", stranger))
                .andExpect(status().isForbidden());
    }

    @Test
    void 추천은_가입하지_않은_관심_분야_스터디를_먼저_보여준다() throws Exception {
        String leader = bearerOf("rec-leader@studyon.dev", "개설자");
        createStudy(leader, "개발 스터디", 5); // IT_PROGRAMMING (createStudy 기본값)
        mockMvc.perform(post("/api/studies").header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"생활 스터디","description":"설명","category":"LIFE","maxMembers":5}
                                """))
                .andExpect(status().isCreated());

        String me = bearerOf("rec-me@studyon.dev", "추천받기"); // 관심 분야 IT_PROGRAMMING
        mockMvc.perform(get("/api/studies/recommended").header("Authorization", me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].study.name").value("개발 스터디"))
                .andExpect(jsonPath("$[0].reasons[0]").value("관심 분야 · 개발/프로그래밍"));

        // 자기가 만든(가입한) 스터디는 추천하지 않는다
        mockMvc.perform(get("/api/studies/recommended").header("Authorization", leader))
                .andExpect(jsonPath("$[*].study.name", not(hasItem("개발 스터디"))));

        mockMvc.perform(get("/api/studies/recommended"))
                .andExpect(status().isUnauthorized());
    }

    private String inviteCode(String bearer, Long studyId) throws Exception {
        return JsonPath.read(mockMvc.perform(post("/api/studies/" + studyId + "/invite-code").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.code");
    }
}
