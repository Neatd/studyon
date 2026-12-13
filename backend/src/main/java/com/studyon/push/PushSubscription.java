package com.studyon.push;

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

/** 브라우저·기기 하나의 푸시 구독 */
@Getter
@Entity
@Table(name = "push_subscriptions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PushSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 600, unique = true)
    private String endpoint;

    @Column(nullable = false, length = 200)
    private String p256dh;

    @Column(nullable = false, length = 100)
    private String auth;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public PushSubscription(Long memberId, String endpoint, String p256dh, String auth, LocalDateTime createdAt) {
        this.endpoint = endpoint;
        update(memberId, p256dh, auth, createdAt);
    }

    /** 같은 브라우저가 다시 구독하거나 다른 계정으로 로그인해 구독하면 주인과 키를 바꾼다 */
    public void update(Long memberId, String p256dh, String auth, LocalDateTime at) {
        this.memberId = memberId;
        this.p256dh = p256dh;
        this.auth = auth;
        this.createdAt = at;
    }
}
