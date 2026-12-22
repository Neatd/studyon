package com.studyon.auth.security;

import com.studyon.auth.service.SecureTokens;
import com.studyon.global.config.AppProperties;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.notification.service.NotificationEvents.SecurityNotice;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;

/**
 * 2단계 인증 (OTP 앱).
 * 켜기: setup(비밀키·QR 내용 발급, 아직 꺼진 상태) → enable(앱에 뜬 코드 확인) → 복구 코드 10개를 한 번만 보여 줌.
 * 끄기·복구 코드 새로 받기: 지금 코드(또는 복구 코드) 확인. 로그인: 비밀번호 다음 단계에서 verify.
 */
@Service
@Transactional
public class TwoFactorService {

    static final String ISSUER = "StudyOn";
    static final int RECOVERY_CODES = 10;
    private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789"; // 헷갈리는 0·o·1·l·i 제외
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MemberRepository memberRepository;
    private final RecoveryCodeRepository recoveryCodeRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final SecretBox box;

    public TwoFactorService(MemberRepository memberRepository, RecoveryCodeRepository recoveryCodeRepository,
                            ApplicationEventPublisher events, Clock clock, AppProperties properties) {
        this.memberRepository = memberRepository;
        this.recoveryCodeRepository = recoveryCodeRepository;
        this.events = events;
        this.clock = clock;
        this.box = new SecretBox(properties.jwt().secret());
    }

    public record Status(boolean enabled, LocalDateTime enabledAt, long recoveryCodesLeft) {
    }

    /** secret 은 QR 을 못 찍을 때 앱에 직접 입력하는 값 */
    public record Setup(String secret, String otpauthUri) {
    }

    public record RecoveryCodes(List<String> codes) {
    }

    @Transactional(readOnly = true)
    public Status status(Long memberId) {
        Member member = member(memberId);
        return new Status(member.isTwoFactorEnabled(), member.getTotpEnabledAt(),
                member.isTwoFactorEnabled() ? recoveryCodeRepository.countByMemberIdAndUsedAtIsNull(memberId) : 0);
    }

    public Setup setup(Long memberId) {
        Member member = member(memberId);
        if (member.isTwoFactorEnabled()) {
            throw new BusinessException(ErrorCode.TWO_FACTOR_ALREADY_ENABLED);
        }
        String secret = Totp.newSecret();
        member.startTwoFactorSetup(box.seal(secret));
        return new Setup(secret, Totp.uri(ISSUER, member.getEmail().endsWith("@social.studyon") ? member.getNickname() : member.getEmail(), secret));
    }

    public RecoveryCodes enable(Long memberId, String code) {
        Member member = member(memberId);
        if (member.isTwoFactorEnabled()) {
            throw new BusinessException(ErrorCode.TWO_FACTOR_ALREADY_ENABLED);
        }
        if (member.getTotpPendingSecret() == null) {
            throw new BusinessException(ErrorCode.TWO_FACTOR_SETUP_REQUIRED);
        }
        OptionalLong step = Totp.verify(box.open(member.getTotpPendingSecret()), code, clock.instant(), null);
        if (step.isEmpty()) {
            throw new BusinessException(ErrorCode.TWO_FACTOR_INVALID_CODE);
        }
        member.enableTwoFactor(LocalDateTime.now(clock), step.getAsLong());
        RecoveryCodes codes = newRecoveryCodes(memberId);
        events.publishEvent(new SecurityNotice(memberId, member.getEmail(), "2단계 인증을 켰어요 🔐",
                "이제 로그인할 때 비밀번호 다음에 인증 앱의 6자리 코드를 입력해요."));
        return codes;
    }

    public void disable(Long memberId, String code) {
        Member member = enabledMember(memberId);
        if (!check(member, code)) {
            throw new BusinessException(ErrorCode.TWO_FACTOR_INVALID_CODE);
        }
        member.disableTwoFactor();
        recoveryCodeRepository.deleteAllByMemberId(memberId);
        events.publishEvent(new SecurityNotice(memberId, member.getEmail(), "2단계 인증을 껐어요",
                "이제 비밀번호만으로 로그인할 수 있어요."));
    }

    /** 지금 인증 앱 코드로 확인하고 복구 코드를 새로 (예전 것은 모두 무효) */
    public RecoveryCodes regenerateRecoveryCodes(Long memberId, String code) {
        Member member = enabledMember(memberId);
        if (!checkTotp(member, code)) {
            throw new BusinessException(ErrorCode.TWO_FACTOR_INVALID_CODE);
        }
        recoveryCodeRepository.deleteAllByMemberId(memberId);
        return newRecoveryCodes(memberId);
    }

    /** 로그인 두 번째 단계: 인증 앱 코드 또는 복구 코드 (복구 코드는 쓰면 사라짐) */
    public boolean verifyForLogin(Long memberId, String code) {
        return check(enabledMember(memberId), code);
    }

    private boolean check(Member member, String code) {
        if (checkTotp(member, code)) {
            return true;
        }
        String normalized = normalizeRecovery(code);
        if (normalized.length() != 10) {
            return false;
        }
        return recoveryCodeRepository.findByMemberIdAndCodeHashAndUsedAtIsNull(member.getId(), SecureTokens.sha256(normalized))
                .map(rc -> {
                    rc.use(LocalDateTime.now(clock));
                    recoveryCodeRepository.flush(); // 세기 전에 "썼음"을 DB 에 반영 (자동 flush 에 기대지 않는다)
                    long left = recoveryCodeRepository.countByMemberIdAndUsedAtIsNull(member.getId());
                    events.publishEvent(new SecurityNotice(member.getId(), member.getEmail(), "복구 코드를 하나 썼어요",
                            "남은 복구 코드는 " + left + "개예요. 인증 앱을 다시 설정하거나 복구 코드를 새로 받아 두세요."));
                    return true;
                })
                .orElse(false);
    }

    private boolean checkTotp(Member member, String code) {
        OptionalLong step = Totp.verify(box.open(member.getTotpSecret()), code, clock.instant(), member.getTotpLastStep());
        step.ifPresent(member::useTotpStep);
        return step.isPresent();
    }

    private RecoveryCodes newRecoveryCodes(Long memberId) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < RECOVERY_CODES; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < 10; j++) {
                sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
            }
            String raw = sb.toString();
            recoveryCodeRepository.save(new RecoveryCode(memberId, SecureTokens.sha256(raw), now));
            codes.add(raw.substring(0, 5) + "-" + raw.substring(5));
        }
        return new RecoveryCodes(codes);
    }

    static String normalizeRecovery(String code) {
        return code == null ? "" : code.replaceAll("[\\s-]", "").toLowerCase(Locale.ROOT);
    }

    private Member enabledMember(Long memberId) {
        Member member = member(memberId);
        if (!member.isTwoFactorEnabled()) {
            throw new BusinessException(ErrorCode.TWO_FACTOR_NOT_ENABLED);
        }
        return member;
    }

    private Member member(Long memberId) {
        return memberRepository.findById(memberId).orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }
}
