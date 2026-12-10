package com.studyon.member.domain;

import com.studyon.global.common.BaseTimeEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

@Getter
@Entity
@Table(name = "members")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member extends BaseTimeEntity {

    public static final int DEFAULT_DAILY_GOAL_MINUTES = 120;
    public static final int MIN_DAILY_GOAL_MINUTES = 10;
    public static final int MAX_DAILY_GOAL_MINUTES = 720;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    /** bcrypt 해시 */
    @Column(nullable = false, length = 100)
    private String password;

    @Column(nullable = false, length = 30)
    private String nickname;

    /** 하루 목표 집중 시간(분) */
    @Column(name = "daily_goal_minutes", nullable = false)
    private int dailyGoalMinutes = DEFAULT_DAILY_GOAL_MINUTES;

    @ElementCollection
    @CollectionTable(name = "member_interests", joinColumns = @JoinColumn(name = "member_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private Set<Category> interests = new HashSet<>();

    public Member(String email, String encodedPassword, String nickname, Set<Category> interests) {
        this.email = email;
        this.password = encodedPassword;
        this.nickname = nickname;
        changeInterests(interests);
    }

    public void changeProfile(String nickname, Set<Category> interests) {
        this.nickname = nickname;
        changeInterests(interests);
    }

    public void changeDailyGoal(int minutes) {
        if (minutes < MIN_DAILY_GOAL_MINUTES || minutes > MAX_DAILY_GOAL_MINUTES) {
            throw new IllegalArgumentException("목표 시간은 10분 ~ 12시간 사이여야 합니다.");
        }
        this.dailyGoalMinutes = minutes;
    }

    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    private void changeInterests(Set<Category> interests) {
        this.interests.clear();
        if (interests != null && !interests.isEmpty()) {
            this.interests.addAll(EnumSet.copyOf(interests));
        }
    }
}
