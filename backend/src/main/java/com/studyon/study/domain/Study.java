package com.studyon.study.domain;

import com.studyon.global.common.BaseTimeEntity;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Category;
import com.studyon.member.domain.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "studies")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Study extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Category category;

    @Column(name = "max_members", nullable = false)
    private int maxMembers;

    /** 목록 조회 때마다 COUNT 쿼리를 날리지 않도록 반정규화한 현재 인원 수 */
    @Column(name = "member_count", nullable = false)
    private int memberCount;

    /**
     * 스터디장. 한 사람이 여러 스터디의 스터디장이 될 수 있으므로 ManyToOne.
     * (기존 코드는 @OneToOne 이라 leader_id 에 unique 제약이 생겨 두 번째 스터디 개설이 실패했음)
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leader_id", nullable = false)
    private Member leader;

    /** 신고 누적 또는 운영자 조치로 숨김 (검색·추천·초대에서 제외) */
    @Column(nullable = false)
    private boolean hidden;

    /** 멤버 1인당 주간 목표(분). null 이면 목표 없음 */
    @Column(name = "weekly_goal_minutes")
    private Integer weeklyGoalMinutes;

    /** 초대 코드. 처음 공유할 때 만들어지고, 스터디장이 새로 만들면 예전 링크는 무효가 된다 */
    @Column(name = "invite_code", length = 12, unique = true)
    private String inviteCode;

    public Study(String name, String description, Category category, int maxMembers, Member leader) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.maxMembers = maxMembers;
        this.leader = leader;
        this.memberCount = 0;
    }

    public void update(String name, String description, Category category, int maxMembers) {
        if (maxMembers < memberCount) {
            throw new BusinessException(ErrorCode.MAX_MEMBERS_TOO_SMALL);
        }
        this.name = name;
        this.description = description;
        this.category = category;
        this.maxMembers = maxMembers;
    }

    public boolean isLeader(Long memberId) {
        return leader.getId().equals(memberId);
    }

    public boolean isFull() {
        return memberCount >= maxMembers;
    }

    /** 반드시 비관적 락(findByIdForUpdate)으로 조회한 상태에서 호출해야 정원 초과가 생기지 않는다. */
    public void increaseMemberCount() {
        if (isFull()) {
            throw new BusinessException(ErrorCode.STUDY_FULL);
        }
        memberCount++;
    }

    public void decreaseMemberCount() {
        if (memberCount > 0) {
            memberCount--;
        }
    }

    public void changeInviteCode(String inviteCode) {
        this.inviteCode = inviteCode;
    }

    public void changeWeeklyGoal(Integer minutes) {
        this.weeklyGoalMinutes = minutes;
    }

    public void changeHidden(boolean hidden) {
        this.hidden = hidden;
    }
}
