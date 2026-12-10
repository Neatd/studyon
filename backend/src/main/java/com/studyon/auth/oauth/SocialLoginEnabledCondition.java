package com.studyon.auth.oauth;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Google 또는 Kakao 의 client-id 와 client-secret 이 모두 설정된 경우에만 소셜 로그인 빈을 만든다.
 */
public class SocialLoginEnabledCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        Environment env = context.getEnvironment();
        return configured(env, "google") || configured(env, "kakao");
    }

    private static boolean configured(Environment env, String provider) {
        return StringUtils.hasText(env.getProperty("app.oauth." + provider + ".client-id"))
                && StringUtils.hasText(env.getProperty("app.oauth." + provider + ".client-secret"));
    }
}
