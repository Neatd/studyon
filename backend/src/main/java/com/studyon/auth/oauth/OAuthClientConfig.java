package com.studyon.auth.oauth;

import com.studyon.global.config.AppProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

import java.util.ArrayList;
import java.util.List;

/**
 * 소셜 로그인 클라이언트 등록.
 * application.yml 의 spring.security.oauth2.client 속성 대신 직접 등록하는 이유:
 * 키가 비어 있는 공급자를 빼고 등록해서, 키가 하나도 없으면 소셜 로그인 자체를 끌 수 있게 하기 위해서다.
 *
 * Redirect URI (Google Cloud Console / Kakao Developers 에 등록):
 *   https://<도메인>/api/login/oauth2/code/google
 *   https://<도메인>/api/login/oauth2/code/kakao
 */
@Configuration
public class OAuthClientConfig {

    static final String REDIRECT_URI = "{baseUrl}/api/login/oauth2/code/{registrationId}";

    @Bean
    @Conditional(SocialLoginEnabledCondition.class)
    public ClientRegistrationRepository clientRegistrationRepository(AppProperties properties) {
        AppProperties.OAuth oauth = properties.oauth();
        List<ClientRegistration> registrations = new ArrayList<>();

        if (oauth.google() != null && oauth.google().configured()) {
            registrations.add(CommonOAuth2Provider.GOOGLE.getBuilder("google")
                    .clientId(oauth.google().clientId())
                    .clientSecret(oauth.google().clientSecret())
                    .redirectUri(REDIRECT_URI)
                    .scope("openid", "profile", "email")
                    .build());
        }
        if (oauth.kakao() != null && oauth.kakao().configured()) {
            registrations.add(ClientRegistration.withRegistrationId("kakao")
                    .clientId(oauth.kakao().clientId())
                    .clientSecret(oauth.kakao().clientSecret())
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri(REDIRECT_URI)
                    .scope("profile_nickname") // 이메일은 비즈니스 앱 심사가 필요해서 받지 않음
                    .authorizationUri("https://kauth.kakao.com/oauth/authorize")
                    .tokenUri("https://kauth.kakao.com/oauth/token")
                    .userInfoUri("https://kapi.kakao.com/v2/user/me")
                    .userNameAttributeName("id")
                    .clientName("Kakao")
                    .build());
        }
        return new InMemoryClientRegistrationRepository(registrations);
    }
}
