package com.studyon.game;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 받은 배지 (언제 받았는지 + 새 배지 알림을 한 번만 보내기 위해) */
@Getter
@Entity
@Table(name = "member_badges")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberBadge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 30)
    private String code;

    @Column(name = "earned_at", nullable = false)
    private LocalDateTime earnedAt;

    public MemberBadge(Long memberId, String code, LocalDateTime earnedAt) {
        this.memberId = memberId;
        this.code = code;
        this.earnedAt = earnedAt;
    }
}
