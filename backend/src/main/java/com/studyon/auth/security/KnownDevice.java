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

/** 로그인한 적 있는 기기 종류 ("Chrome · macOS"). 처음 보는 기기에서 로그인하면 알린다 */
@Getter
@Entity
@Table(name = "known_devices")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class KnownDevice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "device_hash", nullable = false, length = 64)
    private String deviceHash;

    @Column(nullable = false, length = 80)
    private String label;

    @Column(name = "first_seen", nullable = false)
    private LocalDateTime firstSeen;

    @Column(name = "last_seen", nullable = false)
    private LocalDateTime lastSeen;

    public KnownDevice(Long memberId, String deviceHash, String label, LocalDateTime now) {
        this.memberId = memberId;
        this.deviceHash = deviceHash;
        this.label = label;
        this.firstSeen = now;
        this.lastSeen = now;
    }

    public void seen(LocalDateTime now) {
        this.lastSeen = now;
    }
}
