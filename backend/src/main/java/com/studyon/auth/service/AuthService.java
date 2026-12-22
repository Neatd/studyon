package com.studyon.auth.service;

import com.studyon.auth.domain.RefreshToken;
import com.studyon.auth.domain.RefreshTokenRepository;
import com.studyon.auth.dto.AuthDtos.IssuedTokens;
import com.studyon.auth.dto.AuthDtos.LoginRequest;
import com.studyon.auth.dto.AuthDtos.SignupRequest;
import com.studyon.auth.dto.AuthDtos.TokenResponse;
import com.studyon.auth.dto.AuthDtos.TwoFactorChallenge;
import com.studyon.auth.security.ClientInfo;
import com.studyon.auth.security.LoginChallenges;
import com.studyon.auth.security.NewDeviceCheck;
import com.studyon.auth.security.SessionService;
import com.studyon.auth.security.TwoFactorService;
import com.studyon.notification.service.NotificationEvents.SecurityNotice;
import com.studyon.global.config.AppProperties;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.global.security.AccessTokenProvider;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.member.domain.Terms;
import com.studyon.member.dto.MemberDtos.MemberResponse;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthService {

    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenProvider accessTokenProvider;
    private final AppProperties properties;
    private final Clock clock;
    private final MeterRegistry meterRegistry;
    private final LoginChallenges loginChallenges;
    private final TwoFactorService twoFactorService;
    private final SessionService sessionService;
    private final NewDeviceCheck newDeviceCheck;
    private final ApplicationEventPublisher events;

    /** 여러 탭이 동시에 갱신해 같은 토큰이 두 번 오는 경우는 탈취로 보지 않는다 */
    static final Duration REUSE_GRACE = Duration.ofMinutes(1);

    public MemberResponse signup(SignupRequest request) {
        String email = request.email().trim().toLowerCase();
        if (memberRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }
        Member member = new Member(email, passwordEncoder.encode(request.password()), request.nickname().trim(), request.interests());
        member.agreeTerms(Terms.CURRENT_VERSION, LocalDateTime.now(clock), Boolean.TRUE.equals(request.agreeMarketing()));
        return MemberResponse.from(memberRepository.save(member));
    }

    /** 로그인 결과: 바로 토큰이 나오거나(tokens), 2단계 인증 코드가 더 필요하다(challenge) */
    public record LoginOutcome(IssuedTokens tokens, TwoFactorChallenge challenge) {

        static LoginOutcome done(IssuedTokens tokens) {
            return new LoginOutcome(tokens, null);
        }
    }

    public LoginOutcome login(LoginRequest request, ClientInfo client) {
        Member member = memberRepository.findByEmail(request.email().trim().toLowerCase())
                .filter(m -> passwordEncoder.matches(request.password(), m.getPassword()))
                // 이메일이 없는지 비밀번호가 틀렸는지 구분하지 않는다 (계정 존재 여부 노출 방지)
                .orElseThrow(() -> {
                    meterRegistry.counter("studyon.auth.login", "result", "failure").increment();
                    return new BusinessException(ErrorCode.INVALID_CREDENTIALS);
                });
        return passedFirstFactor(member, client);
    }

    /** 소셜 로그인 성공 시: 이미 확인된 회원. 2단계 인증을 켰으면 코드 단계로 */
    public LoginOutcome socialLogin(Long memberId, ClientInfo client) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        return passedFirstFactor(member, client);
    }

    private LoginOutcome passedFirstFactor(Member member, ClientInfo client) {
        if (member.isTwoFactorEnabled()) {
            meterRegistry.counter("studyon.auth.login", "result", "two_factor").increment();
            return new LoginOutcome(null, new TwoFactorChallenge(true, loginChallenges.issue(member.getId()), loginChallenges.ttlSeconds()));
        }
        meterRegistry.counter("studyon.auth.login", "result", "success").increment();
        return LoginOutcome.done(startSession(member, client));
    }

    /**
     * 로그인 두 번째 단계: 인증 앱 코드 또는 복구 코드. 틀리면 시도가 줄고(5번), 다 쓰면 처음부터.
     * 틀린 시도는 롤백되지 않게 (복구 코드를 쓴 기록 등은 성공했을 때만 남는다)
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public IssuedTokens completeTwoFactor(String challenge, String code, ClientInfo client) {
        Long memberId = loginChallenges.peek(challenge)
                .orElseThrow(() -> new BusinessException(ErrorCode.TWO_FACTOR_CHALLENGE_EXPIRED));
        if (!twoFactorService.verifyForLogin(memberId, code)) {
            loginChallenges.fail(challenge);
            meterRegistry.counter("studyon.auth.login", "result", "two_factor_failure").increment();
            throw new BusinessException(ErrorCode.TWO_FACTOR_INVALID_CODE);
        }
        loginChallenges.complete(challenge);
        meterRegistry.counter("studyon.auth.login", "result", "success").increment();
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        return startSession(member, client);
    }

    /**
     * Refresh Token Rotation: 사용한 refresh 토큰은 바로 쓸 수 없게 하고 새 토큰을 발급한다 (같은 기기 = 같은 sessionId).
     * 쓴 토큰은 하루 동안 "썼음"으로 남겨 두고, 그사이 다시 들어오면:
     * - 1분 안: 여러 탭이 동시에 갱신한 경우라 그냥 거절
     * - 그 뒤: 누군가 훔친 토큰을 쓰는 것으로 보고 그 기기를 통째로 로그아웃 + 알림 (원래 사용자도 다시 로그인)
     * 만료·재사용으로 거절해도 그 처리(삭제·로그아웃)는 남아야 하므로 BusinessException 에서는 롤백하지 않는다.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public IssuedTokens refresh(String rawRefreshToken, ClientInfo client) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        RefreshToken saved = refreshTokenRepository.findByTokenHash(hash(rawRefreshToken))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));
        LocalDateTime now = LocalDateTime.now(clock);
        if (saved.isRotated()) {
            if (saved.getRotatedAt().isBefore(now.minus(REUSE_GRACE)) && saved.getSessionId() != null) {
                sessionService.kill(saved.getMemberId(), saved.getSessionId());
                meterRegistry.counter("studyon.auth.refresh_reuse").increment();
                memberRepository.findById(saved.getMemberId()).ifPresent(m -> events.publishEvent(new SecurityNotice(m.getId(), m.getEmail(),
                        "로그인이 끊겼어요: 이미 쓴 인증 토큰이 다시 쓰였어요",
                        (saved.getDevice() == null ? "한 기기" : saved.getDevice()) + "의 로그인을 안전을 위해 끊었어요. 그 기기에서 다시 로그인해 주세요.")));
            }
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        if (saved.isExpired(now)) {
            refreshTokenRepository.delete(saved);
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        saved.rotate(now);
        Member member = memberRepository.findById(saved.getMemberId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));
        String sessionId = saved.getSessionId() != null ? saved.getSessionId() : newSessionId();
        String device = saved.getDevice() != null ? saved.getDevice() : client.device();
        return issueTokens(member, sessionId, device, client.ip(), saved.getSessionStartedAt() != null ? saved.getSessionStartedAt() : now);
    }

    /** 이 기기만 로그아웃 (같은 기기의 지난 토큰까지 지우고 Access Token 도 막음) */
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(hash(rawRefreshToken)).ifPresent(t -> {
            if (t.getSessionId() != null) {
                sessionService.kill(t.getMemberId(), t.getSessionId());
            } else {
                refreshTokenRepository.delete(t);
            }
        });
    }

    /** 새 기기(로그인 한 번)를 시작. 처음 보는 기기 종류면 알린다 */
    private IssuedTokens startSession(Member member, ClientInfo client) {
        LocalDateTime now = LocalDateTime.now(clock);
        newDeviceCheck.check(member, client, now);
        return issueTokens(member, newSessionId(), client.device(), client.ip(), now);
    }

    private IssuedTokens issueTokens(Member member, String sessionId, String device, String ip, LocalDateTime sessionStartedAt) {
        LocalDateTime now = LocalDateTime.now(clock);
        member.recordLogin(now); // 로그인·토큰 갱신 시각 → 주간 활성 사용자 지표
        String rawRefresh = newRandomToken();
        refreshTokenRepository.save(new RefreshToken(member.getId(), hash(rawRefresh), now.plus(properties.jwt().refreshTokenTtl()), now,
                sessionId, device, ip, sessionStartedAt));

        TokenResponse body = new TokenResponse(
                accessTokenProvider.issue(member.getId(), sessionId),
                accessTokenProvider.expiresInSeconds(),
                MemberResponse.from(member));
        return new IssuedTokens(body, rawRefresh);
    }

    private static String newSessionId() {
        return UUID.randomUUID().toString();
    }

    private static String newRandomToken() {
        return SecureTokens.newToken();
    }

    private static String hash(String value) {
        return SecureTokens.sha256(value);
    }
}
