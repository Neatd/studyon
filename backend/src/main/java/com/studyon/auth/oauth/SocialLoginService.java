package com.studyon.auth.oauth;

import com.studyon.member.domain.AuthProvider;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

/**
 * 소셜 로그인 사용자 → 우리 회원으로 연결
 * 1) (공급자, 공급자 id)로 가입된 회원이 있으면 그 회원
 * 2) 공급자가 "인증된 이메일"이라고 보장하고, 같은 이메일의 회원이 있으면 그 계정에 연결
 *    (인증되지 않은 이메일로 연결하면 남의 계정을 가로챌 수 있으므로 하지 않는다)
 * 3) 둘 다 아니면 새로 가입 (비밀번호는 사용할 수 없는 랜덤 값)
 */
@Service
@RequiredArgsConstructor
public class SocialLoginService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    public record SocialProfile(AuthProvider provider, String providerId, String email, boolean emailVerified, String nickname) {
    }

    @Transactional
    public Long loginOrSignup(SocialProfile profile) {
        return memberRepository.findByProviderAndProviderId(profile.provider(), profile.providerId())
                .map(Member::getId)
                .orElseGet(() -> linkOrCreate(profile));
    }

    private Long linkOrCreate(SocialProfile profile) {
        String email = profile.email() == null ? null : profile.email().trim().toLowerCase(Locale.ROOT);
        if (email != null && profile.emailVerified()) {
            var existing = memberRepository.findByEmail(email);
            if (existing.isPresent()) {
                existing.get().linkSocial(profile.provider(), profile.providerId());
                return existing.get().getId();
            }
        }
        // 이메일을 주지 않는 공급자(Kakao 기본 권한)는 내부용 주소를 만든다 (로그인에는 쓰이지 않음)
        String memberEmail = email != null && !memberRepository.existsByEmail(email)
                ? email
                : profile.provider().name().toLowerCase(Locale.ROOT) + "_" + profile.providerId() + "@social.studyon";
        Member member = Member.social(
                profile.provider(),
                profile.providerId(),
                memberEmail,
                passwordEncoder.encode(UUID.randomUUID().toString()),
                nickname(profile));
        return memberRepository.save(member).getId();
    }

    /** 닉네임 규칙(2~30자)에 맞춘다 */
    static String nickname(SocialProfile profile) {
        String name = profile.nickname() == null ? "" : profile.nickname().trim();
        if (name.length() > 30) {
            name = name.substring(0, 30);
        }
        if (name.length() < 2) {
            String id = profile.providerId();
            name = "스터디어" + id.substring(Math.max(0, id.length() - 4));
        }
        return name;
    }
}
