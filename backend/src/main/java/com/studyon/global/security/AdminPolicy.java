package com.studyon.global.security;

import com.studyon.global.config.AppProperties;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.MemberRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 운영자 판단: 별도 권한 테이블 없이 환경변수 ADMIN_EMAILS 로 지정한다 (1인 운영에 충분하고, 코드·DB 수정 없이 바꿀 수 있음).
 * 운영자가 늘거나 권한을 나눠야 하면 members.role 컬럼 + @PreAuthorize 로 옮기면 된다.
 */
@Component
public class AdminPolicy {

    private final Set<String> adminEmails;
    private final MemberRepository memberRepository;

    public AdminPolicy(AppProperties properties, MemberRepository memberRepository) {
        List<String> emails = properties.admin() == null || properties.admin().emails() == null
                ? List.of() : properties.admin().emails();
        this.adminEmails = emails.stream()
                .filter(Objects::nonNull)
                .map(e -> e.trim().toLowerCase(Locale.ROOT))
                .filter(e -> !e.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        this.memberRepository = memberRepository;
    }

    /** 운영자 이메일 (소문자). 장애 알림 받는 사람 */
    public Set<String> emails() {
        return adminEmails;
    }

    public boolean isAdmin(Long memberId) {
        return !adminEmails.isEmpty() && memberRepository.findById(memberId)
                .map(m -> m.getEmail() != null && adminEmails.contains(m.getEmail().toLowerCase(Locale.ROOT)))
                .orElse(false);
    }

    public void requireAdmin(Long memberId) {
        if (!isAdmin(memberId)) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }
    }
}
