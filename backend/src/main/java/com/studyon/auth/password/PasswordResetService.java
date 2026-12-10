package com.studyon.auth.password;

import com.studyon.auth.domain.RefreshTokenRepository;
import com.studyon.auth.service.SecureTokens;
import com.studyon.global.config.AppProperties;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.global.mail.MailService;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 비밀번호 재설정
 * 1) 이메일을 받으면 (가입 여부와 상관없이 같은 응답) 30분짜리 1회용 링크를 메일로 보낸다
 * 2) 링크의 토큰 + 새 비밀번호로 변경 → 토큰 폐기, 모든 기기에서 로그아웃
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PasswordResetService {

    /** 한 계정에 1시간 동안 보낼 수 있는 재설정 메일 수 (메일 폭탄 방지) */
    static final int MAX_REQUESTS_PER_HOUR = 3;

    private final MemberRepository memberRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final AppProperties properties;
    private final Clock clock;

    public void requestReset(String rawEmail) {
        String email = rawEmail.trim().toLowerCase();
        // 계정 존재 여부를 응답으로 노출하지 않는다: 없으면 조용히 끝
        memberRepository.findByEmail(email).ifPresent(this::sendResetMail);
    }

    private void sendResetMail(Member member) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (tokenRepository.countByMemberIdAndCreatedAtAfter(member.getId(), now.minusHours(1)) >= MAX_REQUESTS_PER_HOUR) {
            log.info("비밀번호 재설정 요청 한도 초과 memberId={}", member.getId());
            return;
        }
        Duration ttl = properties.mail().passwordResetTtl();
        String raw = SecureTokens.newToken();
        tokenRepository.save(new PasswordResetToken(member.getId(), SecureTokens.sha256(raw), now.plus(ttl), now));

        String link = properties.mail().baseUrl() + "/reset-password?token=" + raw;
        mailService.send(member.getEmail(), "[StudyOn] 비밀번호 재설정 안내", """
                %s님, 안녕하세요.

                아래 링크에서 새 비밀번호를 설정할 수 있어요. (%d분 동안 1번만 사용할 수 있어요)
                %s

                직접 요청하지 않았다면 이 메일을 무시하세요. 비밀번호는 바뀌지 않습니다.
                - StudyOn
                """.formatted(member.getNickname(), ttl.toMinutes(), link));
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public void reset(String rawToken, String newPassword) {
        PasswordResetToken token = tokenRepository.findByTokenHash(SecureTokens.sha256(rawToken))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RESET_TOKEN));
        if (token.isExpired(LocalDateTime.now(clock))) {
            tokenRepository.delete(token);
            throw new BusinessException(ErrorCode.INVALID_RESET_TOKEN);
        }
        Member member = memberRepository.findById(token.getMemberId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RESET_TOKEN));
        member.changePassword(passwordEncoder.encode(newPassword));
        // 이 회원의 다른 재설정 링크도 모두 무효화하고, 혹시 모를 탈취 세션을 끊는다
        tokenRepository.deleteAllByMemberId(member.getId());
        refreshTokenRepository.deleteAllByMemberId(member.getId());
    }

    @Scheduled(cron = "0 10 4 * * *", zone = "Asia/Seoul")
    public void deleteExpired() {
        int deleted = tokenRepository.deleteExpired(LocalDateTime.now(clock));
        log.info("만료된 비밀번호 재설정 토큰 {}건 삭제", deleted);
    }
}
