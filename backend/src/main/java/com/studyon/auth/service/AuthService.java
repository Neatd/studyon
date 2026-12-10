package com.studyon.auth.service;

import com.studyon.auth.domain.RefreshToken;
import com.studyon.auth.domain.RefreshTokenRepository;
import com.studyon.auth.dto.AuthDtos.IssuedTokens;
import com.studyon.auth.dto.AuthDtos.LoginRequest;
import com.studyon.auth.dto.AuthDtos.SignupRequest;
import com.studyon.auth.dto.AuthDtos.TokenResponse;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenProvider accessTokenProvider;
    private final AppProperties properties;
    private final Clock clock;
    private final MeterRegistry meterRegistry;

    public MemberResponse signup(SignupRequest request) {
        String email = request.email().trim().toLowerCase();
        if (memberRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_EMAIL);
        }
        Member member = new Member(email, passwordEncoder.encode(request.password()), request.nickname().trim(), request.interests());
        member.agreeTerms(Terms.CURRENT_VERSION, LocalDateTime.now(clock), request.agreeMarketing());
        return MemberResponse.from(memberRepository.save(member));
    }

    public IssuedTokens login(LoginRequest request) {
        Member member = memberRepository.findByEmail(request.email().trim().toLowerCase())
                .filter(m -> passwordEncoder.matches(request.password(), m.getPassword()))
                // 이메일이 없는지 비밀번호가 틀렸는지 구분하지 않는다 (계정 존재 여부 노출 방지)
                .orElseThrow(() -> {
                    meterRegistry.counter("studyon.auth.login", "result", "failure").increment();
                    return new BusinessException(ErrorCode.INVALID_CREDENTIALS);
                });
        meterRegistry.counter("studyon.auth.login", "result", "success").increment();
        return issueTokens(member);
    }

    /**
     * Refresh Token Rotation: 사용한 refresh 토큰은 즉시 폐기하고 새 토큰을 발급한다.
     * 탈취된 토큰이 한 번 쓰이면 원래 사용자의 다음 갱신이 실패하므로 이상 징후를 알 수 있다.
     * 만료된 토큰도 삭제는 반영되어야 하므로 BusinessException 에서는 롤백하지 않는다.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public IssuedTokens refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        RefreshToken saved = refreshTokenRepository.findByTokenHash(hash(rawRefreshToken))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));
        refreshTokenRepository.delete(saved);
        if (saved.isExpired(LocalDateTime.now(clock))) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        Member member = memberRepository.findById(saved.getMemberId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));
        return issueTokens(member);
    }

    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(hash(rawRefreshToken))
                .ifPresent(refreshTokenRepository::delete);
    }

    /** 소셜 로그인 성공 시: 이미 확인된 회원에게 토큰 발급 */
    public IssuedTokens issueFor(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        return issueTokens(member);
    }

    private IssuedTokens issueTokens(Member member) {
        LocalDateTime now = LocalDateTime.now(clock);
        String rawRefresh = newRandomToken();
        refreshTokenRepository.save(new RefreshToken(
                member.getId(), hash(rawRefresh), now.plus(properties.jwt().refreshTokenTtl()), now));

        TokenResponse body = new TokenResponse(
                accessTokenProvider.issue(member.getId()),
                accessTokenProvider.expiresInSeconds(),
                MemberResponse.from(member));
        return new IssuedTokens(body, rawRefresh);
    }

    private static String newRandomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
