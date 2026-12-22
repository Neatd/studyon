package com.studyon.global.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.studyon.global.config.AppProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * Access Token(JWT, HS256) 발급/검증 설정
 * 별도 라이브러리(jjwt 등) 없이 Spring Security 가 내장한 Nimbus 구현을 사용한다.
 */
@Configuration
public class JwtConfig {

    @Bean
    public JwtEncoder jwtEncoder(AppProperties properties) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey(properties.jwt().secret())));
    }

    @Bean
    public JwtDecoder jwtDecoder(AppProperties properties, RevokedSessions revokedSessions) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey(properties.jwt().secret()))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // 로그아웃시킨 기기(세션)의 토큰은 만료 전이라도 거절 (RevokedSessions)
        OAuth2TokenValidator<Jwt> notRevoked = jwt -> revokedSessions.isRevoked(jwt.getClaimAsString(AccessTokenProvider.SESSION_CLAIM))
                ? OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "로그아웃된 기기예요.", null))
                : OAuth2TokenValidatorResult.success();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.jwt().issuer()), notRevoked));
        return decoder;
    }

    static SecretKey secretKey(String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT secret 은 32바이트 이상이어야 합니다.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
