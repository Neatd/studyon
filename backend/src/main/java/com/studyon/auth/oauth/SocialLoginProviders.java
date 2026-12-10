package com.studyon.auth.oauth;

import com.studyon.global.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** 키가 설정되어 사용할 수 있는 소셜 로그인 공급자 목록 */
@Component
@RequiredArgsConstructor
public class SocialLoginProviders {

    private final AppProperties properties;

    public List<String> enabled() {
        List<String> providers = new ArrayList<>();
        AppProperties.OAuth oauth = properties.oauth();
        if (oauth == null) {
            return providers;
        }
        if (oauth.google() != null && oauth.google().configured()) providers.add("google");
        if (oauth.kakao() != null && oauth.kakao().configured()) providers.add("kakao");
        return providers;
    }

    public boolean anyEnabled() {
        return !enabled().isEmpty();
    }
}
