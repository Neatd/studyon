package com.studyon.study.service;

import com.studyon.member.domain.Category;
import com.studyon.member.domain.Member;
import com.studyon.study.domain.Study;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class StudyRecommenderTest {

    private final Member leader = new Member("lead@test.com", "{noop}pw", "리더", Set.of());

    @Test
    void 관심_분야가_같은_스터디를_먼저_추천하고_이유를_알려준다() {
        Study it = study(1L, Category.IT_PROGRAMMING, 1, 10);
        Study career = study(2L, Category.CAREER, 1, 10);

        List<StudyRecommender.Scored> ranked = StudyRecommender.rank(
                List.of(career, it), Set.of(Category.IT_PROGRAMMING), Map.of(), 10);

        assertThat(ranked).extracting(StudyRecommender.Scored::study).containsExactly(it, career);
        assertThat(ranked.getFirst().reasons()).anyMatch(r -> r.startsWith("관심 분야"));
    }

    @Test
    void 관심_분야가_같으면_최근에_함께_많이_공부한_스터디가_먼저다() {
        Study quiet = study(1L, Category.ACADEMICS, 3, 10);
        Study active = study(2L, Category.ACADEMICS, 3, 10);

        List<StudyRecommender.Scored> ranked = StudyRecommender.rank(
                List.of(quiet, active), Set.of(Category.ACADEMICS), Map.of(2L, 12 * 3600L), 10);

        assertThat(ranked.getFirst().study()).isEqualTo(active);
        assertThat(ranked.getFirst().reasons()).contains("이번 주 12시간 함께 공부");
    }

    @Test
    void 활동_점수는_상한이_있어서_관심_분야를_뒤집지_못한다() {
        Study interest = study(1L, Category.IT_PROGRAMMING, 1, 10);
        Study busyOther = study(2L, Category.LIFE, 9, 10);

        List<StudyRecommender.Scored> ranked = StudyRecommender.rank(
                List.of(busyOther, interest), Set.of(Category.IT_PROGRAMMING), Map.of(2L, 500 * 3600L), 10);

        assertThat(ranked.getFirst().study()).isEqualTo(interest);
        assertThat(ranked.get(1).reasons()).contains("자리 1개 남음");
    }

    @Test
    void 개수를_제한한다() {
        List<Study> many = List.of(study(1L, Category.LIFE, 1, 5), study(2L, Category.LIFE, 1, 5), study(3L, Category.LIFE, 1, 5));
        assertThat(StudyRecommender.rank(many, Set.of(), Map.of(), 2)).hasSize(2);
    }

    @Test
    void 초대_코드는_헷갈리는_문자_없이_8자리이고_입력을_정규화한다() {
        String code = InviteCodes.generate();
        assertThat(code).hasSize(8).doesNotContain("0", "O", "1", "I", "L");
        assertThat(InviteCodes.normalize(" abcd2345 ")).isEqualTo("ABCD2345");
    }

    private Study study(Long id, Category category, int memberCount, int maxMembers) {
        Study study = new Study("스터디" + id, "설명", category, maxMembers, leader);
        ReflectionTestUtils.setField(study, "id", id);
        ReflectionTestUtils.setField(study, "memberCount", memberCount);
        return study;
    }
}
