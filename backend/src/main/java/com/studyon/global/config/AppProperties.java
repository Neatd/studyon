package com.studyon.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * application.yml 의 app.* 설정을 타입 안전하게 바인딩한다.
 * (기존 코드는 DB 비밀번호 등을 yml 에 직접 적어 깃허브에 노출되었음 → 모두 환경변수로 주입)
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String zone,
        Jwt jwt,
        Cors cors,
        LiveKit livekit
) {

    public record Jwt(
            String issuer,
            String secret,
            Duration accessTokenTtl,
            Duration refreshTokenTtl,
            boolean secureCookie
    ) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record LiveKit(
            String url,
            String apiKey,
            String apiSecret,
            Duration tokenTtl
    ) {
    }
}
