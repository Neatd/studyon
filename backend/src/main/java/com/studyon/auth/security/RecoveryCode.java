package com.studyon.auth.security;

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

/** 2단계 인증 복구 코드 한 개 (원문은 켤 때 한 번만 보여 주고 해시만 저장, 한 번 쓰면 끝) */
@Getter
@Entity
@Table(name = "recovery_codes")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecoveryCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "code_hash", nullable = false, length = 64)
    private String codeHash;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public RecoveryCode(Long memberId, String codeHash, LocalDateTime createdAt) {
        this.memberId = memberId;
        this.codeHash = codeHash;
        this.createdAt = createdAt;
    }

    public void use(LocalDateTime now) {
        this.usedAt = now;
    }
}
