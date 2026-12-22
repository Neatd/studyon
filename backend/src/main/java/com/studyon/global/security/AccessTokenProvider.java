package com.studyon.global.security;

import com.studyon.global.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

@Component
@RequiredArgsConstructor
public class AccessTokenProvider {

    private final JwtEncoder jwtEncoder;
    private final AppProperties properties;
    private final Clock clock;

    /** 로그인한 기기(세션) id. 기기별 로그아웃 때 이 값으로 Access Token 도 막는다 (RevokedSessions) */
    public static final String SESSION_CLAIM = "sid";

    /**
     * subject 에 회원 id 를 담은 Access Token 을 발급한다. (짧은 수명: 기본 15분)
     */
    public String issue(Long memberId) {
        return issue(memberId, null);
    }

    public String issue(Long memberId, String sessionId) {
        Instant now = clock.instant();
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder()
                .issuer(properties.jwt().issuer())
                .subject(String.valueOf(memberId))
                .issuedAt(now)
                .expiresAt(now.plus(properties.jwt().accessTokenTtl()));
        if (sessionId != null) {
            builder.claim(SESSION_CLAIM, sessionId);
        }
        JwtClaimsSet claims = builder.build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long expiresInSeconds() {
        return properties.jwt().accessTokenTtl().toSeconds();
    }
}
