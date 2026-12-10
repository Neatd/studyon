package com.studyon.study.domain;

import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Category;
import com.studyon.member.domain.Member;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 도메인 규칙 단위 테스트 (스프링 없이 빠르게 실행) */
class StudyTest {

    private final Member leader = new Member("a@test.com", "{noop}pw", "리더", Set.of());

    @Test
    @DisplayName("정원이 차면 더 이상 인원을 늘릴 수 없다")
    void cannotExceedMaxMembers() {
        Study study = new Study("스터디", "설명", Category.IT, 2, leader);
        study.increaseMemberCount();
        study.increaseMemberCount();

        assertThat(study.isFull()).isTrue();
        assertThatThrownBy(study::increaseMemberCount)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.STUDY_FULL);
    }

    @Test
    @DisplayName("정원을 현재 인원보다 작게 수정할 수 없다")
    void cannotShrinkBelowCurrentMembers() {
        Study study = new Study("스터디", "설명", Category.IT, 5, leader);
        study.increaseMemberCount();
        study.increaseMemberCount();
        study.increaseMemberCount();

        assertThatThrownBy(() -> study.update("스터디", "설명", Category.IT, 2))
                .isInstanceOf(BusinessException.class);
    }
}
