package com.studyon.study;

import com.studyon.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudyApiTest extends IntegrationTest {

    @Test
    @DisplayName("스터디를 개설하면 개설자가 스터디장으로 자동 가입된다")
    void createStudy() throws Exception {
        String leader = bearerOf("leader@test.com", "리더");
        Long studyId = createStudy(leader, "알고리즘 스터디", 4);

        mockMvc.perform(get("/api/studies/{id}", studyId).header("Authorization", leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.myRole").value("LEADER"))
                .andExpect(jsonPath("$.category.label").value("개발/프로그래밍"));
    }

    @Test
    @DisplayName("한 사람이 스터디를 여러 개 개설할 수 있다 (기존: OneToOne 제약으로 두 번째부터 500)")
    void createMultipleStudies() throws Exception {
        String leader = bearerOf("multi@test.com", "멀티");
        createStudy(leader, "첫 번째", 4);
        createStudy(leader, "두 번째", 4);

        mockMvc.perform(get("/api/studies/me").header("Authorization", leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    @DisplayName("비로그인으로 검색 가능하고, 키워드/페이지 정보가 응답된다")
    void search() throws Exception {
        String leader = bearerOf("search@test.com", "검색");
        createStudy(leader, "토익 스터디", 4);
        createStudy(leader, "자바 스터디", 4);

        mockMvc.perform(get("/api/studies").param("keyword", "토익"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].name").value("토익 스터디"))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    @DisplayName("중복 가입은 409, 정원이 차면 409 STUDY_FULL")
    void joinRules() throws Exception {
        String leader = bearerOf("l@test.com", "리더");
        String member = bearerOf("m@test.com", "멤버");
        String late = bearerOf("late@test.com", "늦은사람");
        Long studyId = createStudy(leader, "2인 스터디", 2);

        mockMvc.perform(post("/api/studies/{id}/members", studyId).header("Authorization", member))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.memberCount").value(2))
                .andExpect(jsonPath("$.myRole").value("MEMBER"));

        mockMvc.perform(post("/api/studies/{id}/members", studyId).header("Authorization", member))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_JOINED"));

        mockMvc.perform(post("/api/studies/{id}/members", studyId).header("Authorization", late))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDY_FULL"));
    }

    @Test
    @DisplayName("스터디장은 탈퇴할 수 없고, 일반 멤버는 탈퇴할 수 있다")
    void leaveRules() throws Exception {
        String leader = bearerOf("l2@test.com", "리더");
        String member = bearerOf("m2@test.com", "멤버");
        Long studyId = createStudy(leader, "탈퇴 테스트", 4);
        mockMvc.perform(post("/api/studies/{id}/members", studyId).header("Authorization", member))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/studies/{id}/members/me", studyId).header("Authorization", leader))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LEADER_CANNOT_LEAVE"));

        mockMvc.perform(delete("/api/studies/{id}/members/me", studyId).header("Authorization", member))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/studies/{id}", studyId))
                .andExpect(jsonPath("$.memberCount").value(1));
    }

    @Test
    @DisplayName("게시판은 스터디 멤버만 읽고 쓸 수 있다")
    void postsAreMemberOnly() throws Exception {
        String leader = bearerOf("l3@test.com", "리더");
        String outsider = bearerOf("o3@test.com", "외부인");
        Long studyId = createStudy(leader, "게시판 테스트", 4);

        mockMvc.perform(post("/api/studies/{id}/posts", studyId)
                        .header("Authorization", leader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"첫 글","content":"안녕하세요"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.editable").value(true));

        mockMvc.perform(get("/api/studies/{id}/posts", studyId).header("Authorization", outsider))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_MEMBER"));

        mockMvc.perform(get("/api/studies/{id}/posts", studyId).header("Authorization", leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("첫 글"));
    }

    @Test
    @DisplayName("스터디장이 아니면 스터디를 삭제할 수 없다")
    void onlyLeaderCanDelete() throws Exception {
        String leader = bearerOf("l4@test.com", "리더");
        String member = bearerOf("m4@test.com", "멤버");
        Long studyId = createStudy(leader, "삭제 테스트", 4);
        mockMvc.perform(post("/api/studies/{id}/members", studyId).header("Authorization", member));

        mockMvc.perform(delete("/api/studies/{id}", studyId).header("Authorization", member))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDY_LEADER"));

        mockMvc.perform(delete("/api/studies/{id}", studyId).header("Authorization", leader))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/studies/{id}", studyId))
                .andExpect(status().isNotFound());
    }
}
