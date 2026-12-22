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

import java.time.LocalDateTime;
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

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    @Column(nullable = false, length = 30)
    private String nickname;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AuthProvider provider = AuthProvider.LOCAL;

    /** 소셜 로그인 공급자의 사용자 id (Google sub, Kakao id). LOCAL 이면 null */
    @Column(name = "provider_id", length = 100)
    private String providerId;

    /** 동의한 약관 버전 (약관이 바뀌면 다시 동의를 받기 위해 버전을 저장) */
    @Column(name = "terms_version", length = 20)
    private String termsVersion;

    @Column(name = "terms_agreed_at")
    private LocalDateTime termsAgreedAt;

    @Column(name = "marketing_agreed", nullable = false)
    private boolean marketingAgreed;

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

    /** 소셜 로그인으로 가입. 비밀번호는 사용할 수 없는 랜덤 값(해시)을 넣는다 */
    public static Member social(AuthProvider provider, String providerId, String email, String unusablePassword, String nickname) {
        Member member = new Member(email, unusablePassword, nickname, Set.of());
        member.provider = provider;
        member.providerId = providerId;
        return member;
    }

    /** 같은 이메일로 가입된 기존 계정에 소셜 로그인을 연결 */
    public void linkSocial(AuthProvider provider, String providerId) {
        this.provider = provider;
        this.providerId = providerId;
    }

    /** 이용약관·개인정보 처리방침(필수) 동의 기록 */
    public void agreeTerms(String version, LocalDateTime agreedAt, boolean marketing) {
        this.termsVersion = version;
        this.termsAgreedAt = agreedAt;
        this.marketingAgreed = marketing;
    }

    public boolean hasAgreedTerms(String currentVersion) {
        return termsAgreedAt != null && currentVersion.equals(termsVersion);
    }

    public boolean isSocial() {
        return provider != AuthProvider.LOCAL;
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

    // ── 2단계 인증 (비밀키는 SecretBox 로 암호화된 값) ──

    @Column(name = "totp_secret", length = 200)
    private String totpSecret;

    @Column(name = "totp_pending_secret", length = 200)
    private String totpPendingSecret;

    @Column(name = "totp_enabled_at")
    private LocalDateTime totpEnabledAt;

    /** 마지막으로 인정한 TOTP 시간 칸 (같은 코드 재사용 방지) */
    @Column(name = "totp_last_step")
    private Long totpLastStep;

    public boolean isTwoFactorEnabled() {
        return totpSecret != null;
    }

    public void startTwoFactorSetup(String sealedSecret) {
        this.totpPendingSecret = sealedSecret;
    }

    public void enableTwoFactor(LocalDateTime now, long usedStep) {
        this.totpSecret = totpPendingSecret;
        this.totpPendingSecret = null;
        this.totpEnabledAt = now;
        this.totpLastStep = usedStep;
    }

    public void useTotpStep(long step) {
        this.totpLastStep = step;
    }

    public void disableTwoFactor() {
        this.totpSecret = null;
        this.totpPendingSecret = null;
        this.totpEnabledAt = null;
        this.totpLastStep = null;
    }

    public void recordLogin(LocalDateTime at) {
        this.lastLoginAt = at;
    }
}
