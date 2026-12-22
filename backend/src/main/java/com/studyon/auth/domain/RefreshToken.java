package com.studyon.auth.domain;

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

/**
 * Refresh Token 저장소
 * 토큰 원문이 아니라 SHA-256 해시만 저장한다. DB 가 유출되어도 토큰을 재사용할 수 없다.
 * 한 기기(로그인 한 번)의 토큰은 쓸 때마다 바뀌어도 같은 sessionId 로 묶인다 → "로그인한 기기" 목록·기기별 로그아웃.
 * 쓴 토큰은 rotatedAt 을 남겨 잠시 두고, 그사이 다시 쓰이면 탈취로 본다 (AuthService.refresh).
 */
@Getter
@Entity
@Table(name = "refresh_tokens")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    /** 이 토큰을 만든 시각 = 그 기기가 마지막으로 쓰인 시각 */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "session_id", length = 40)
    private String sessionId;

    /** "Chrome · macOS" (DeviceLabel) */
    @Column(length = 80)
    private String device;

    @Column(length = 45)
    private String ip;

    @Column(name = "session_started_at")
    private LocalDateTime sessionStartedAt;

    /** 새 토큰으로 바뀐 시각 (null 이면 아직 유효한 최신 토큰) */
    @Column(name = "rotated_at")
    private LocalDateTime rotatedAt;

    public RefreshToken(Long memberId, String tokenHash, LocalDateTime expiresAt, LocalDateTime createdAt) {
        this(memberId, tokenHash, expiresAt, createdAt, null, null, null, createdAt);
    }

    public RefreshToken(Long memberId, String tokenHash, LocalDateTime expiresAt, LocalDateTime createdAt,
                        String sessionId, String device, String ip, LocalDateTime sessionStartedAt) {
        this.memberId = memberId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
        this.sessionId = sessionId;
        this.device = device;
        this.ip = ip;
        this.sessionStartedAt = sessionStartedAt;
    }

    public boolean isRotated() {
        return rotatedAt != null;
    }

    public void rotate(LocalDateTime now) {
        this.rotatedAt = now;
    }

    public boolean isExpired(LocalDateTime now) {
        return !expiresAt.isAfter(now);
    }
}
