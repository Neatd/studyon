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
