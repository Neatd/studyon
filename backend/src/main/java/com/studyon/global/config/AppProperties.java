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
        LiveKit livekit,
        Coach coach,
        OAuth oauth,
        RateLimit rateLimit,
        Mail mail,
        Admin admin,
        Ai ai,
        Push push
) {

    /**
     * 웹 푸시. VAPID 키를 비워 두면 서버가 처음 한 번 만들어 DB(app_settings)에 저장해 계속 쓴다.
     * 키를 바꾸면 기존 구독이 모두 무효가 되므로 한 번 정하면 그대로 둔다.
     * subject: 푸시 서비스가 문제 시 연락할 주소 (mailto: 또는 https:)
     */
    public record Push(String vapidPublicKey, String vapidPrivateKey, String subject) {
    }

    /**
     * AI 노트북(자료 기반 질문·문제집·카드). API 키와 모델은 coach 설정을 함께 쓴다.
     * dailyLimitPerMember 를 넘으면 AI 대신 규칙 기반(오프라인) 방식으로 만든다 → 무료 한도 안에서 운영
     * thinkingLevel: Gemini 3 모델이 답하기 전에 "생각"하는 정도 (minimal·low·medium·high, 비우면 모델 기본값).
     * 기본값으로 두면 첫 글자까지 20초 가까이 걸려 학습 도우미 답변에는 low 를 쓴다.
     */
    public record Ai(int dailyLimitPerMember, Duration timeout, int maxPdfMegabytes, int maxPdfPages,
                     int maxSourcesPerNotebook, int maxNotebooksPerMember, String thinkingLevel) {
    }

    /** 운영자 이메일 목록 (ADMIN_EMAILS=a@x.com,b@y.com). 이 이메일로 가입한 회원만 /admin 에 들어갈 수 있다 */
    public record Admin(List<String> emails) {
    }

    /**
     * 메일 발송. baseUrl 은 메일 속 링크의 주소 (도메인을 바꾸면 APP_BASE_URL 만 바꾸면 된다)
     * SMTP 서버 자체는 spring.mail.* (MAIL_HOST 등) 로 설정하고, 비어 있으면 메일 내용을 로그로만 남긴다.
     */
    public record Mail(String from, String baseUrl, Duration passwordResetTtl) {
    }

    /** IP 별 요청 수 제한 (무차별 로그인 시도, 과도한 호출 방지) */
    public record RateLimit(boolean enabled, int authPerMinute, int apiPerMinute) {
    }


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

    /** AI 학습 코치 (Gemini). apiKey 가 비어 있으면 규칙 기반 리포트로 동작한다 */
    public record Coach(
            String geminiApiKey,
            String model,
            String baseUrl,
            Duration timeout,
            int dailyLimitPerMember
    ) {
        public boolean aiEnabled() {
            return geminiApiKey != null && !geminiApiKey.isBlank();
        }
    }

    /**
     * 소셜 로그인. client-id 가 비어 있는 공급자는 비활성화된다 (둘 다 비면 소셜 로그인 버튼이 안 보임)
     * Kakao 는 보안을 위해 Client Secret 을 켜고 함께 설정해야 활성화된다.
     */
    public record OAuth(Client google, Client kakao, String successRedirect, String failureRedirect) {
        public record Client(String clientId, String clientSecret) {
            public boolean configured() {
                return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
            }
        }
    }

    public record LiveKit(
            String url,
            String apiKey,
            String apiSecret,
            Duration tokenTtl
    ) {
    }
}
