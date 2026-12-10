package com.studyon.study.dto;

import com.studyon.member.domain.Category;
import com.studyon.study.domain.Study;
import com.studyon.study.domain.StudyMember;
import com.studyon.study.domain.StudyRole;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class StudyDtos {

    private StudyDtos() {
    }

    public record StudyRequest(
            @NotBlank @Size(max = 50) String name,
            @NotBlank @Size(max = 1000) String description,
            @NotNull Category category,
            @NotNull @Min(2) @Max(50) Integer maxMembers
    ) {
    }

    public record CategoryResponse(String code, String label) {
        public static CategoryResponse from(Category category) {
            return new CategoryResponse(category.name(), category.label());
        }
    }

    public record LeaderResponse(Long id, String nickname) {
    }

    /** 목록용 */
    public record StudySummary(
            Long id,
            String name,
            String description,
            CategoryResponse category,
            int memberCount,
            int maxMembers,
            boolean full,
            LeaderResponse leader,
            LocalDateTime createdAt
    ) {
        public static StudySummary from(Study study) {
            return new StudySummary(
                    study.getId(),
                    study.getName(),
                    study.getDescription(),
                    CategoryResponse.from(study.getCategory()),
                    study.getMemberCount(),
                    study.getMaxMembers(),
                    study.isFull(),
                    new LeaderResponse(study.getLeader().getId(), study.getLeader().getNickname()),
                    study.getCreatedAt());
        }
    }

    /** 상세용: 로그인 사용자의 역할(myRole)을 함께 내려줘서 프론트가 버튼(가입/탈퇴/수정)을 결정한다 */
    public record StudyDetail(
            Long id,
            String name,
            String description,
            CategoryResponse category,
            int memberCount,
            int maxMembers,
            boolean full,
            LeaderResponse leader,
            LocalDateTime createdAt,
            StudyRole myRole,
            Integer weeklyGoalMinutes
    ) {
        public static StudyDetail of(Study study, StudyRole myRole) {
            StudySummary s = StudySummary.from(study);
            return new StudyDetail(s.id(), s.name(), s.description(), s.category(), s.memberCount(),
                    s.maxMembers(), s.full(), s.leader(), s.createdAt(), myRole, study.getWeeklyGoalMinutes());
        }
    }

    public record StudyMemberResponse(
            Long memberId,
            String nickname,
            StudyRole role,
            LocalDateTime joinedAt
    ) {
        public static StudyMemberResponse from(StudyMember sm) {
            return new StudyMemberResponse(sm.getMember().getId(), sm.getMember().getNickname(), sm.getRole(), sm.getJoinedAt());
        }
    }

    /** 추천 스터디 + 추천 이유 (예: "관심 분야 · 개발/프로그래밍", "이번 주 12시간 함께 공부") */
    public record RecommendedStudy(StudySummary study, List<String> reasons) {
    }

    /** 초대 링크: 프론트 주소 /invite/{code} */
    public record InviteCodeResponse(String code) {
    }
}
