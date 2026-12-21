package com.studyon.global.security;

import com.studyon.auth.oauth.OAuthLoginHandlers;
import com.studyon.global.config.AppProperties;
import com.studyon.global.error.ErrorCode;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   ObjectProvider<ClientRegistrationRepository> clientRegistrations,
                                                   OAuthLoginHandlers oauthHandlers) throws Exception {
        // 소셜 로그인 키가 설정된 경우에만 OAuth2 로그인 활성화
        // 주소를 /api 아래로 둬서 nginx 의 /api 프록시를 그대로 탄다
        if (clientRegistrations.getIfAvailable() != null) {
            http.oauth2Login(o -> o
                    .authorizationEndpoint(a -> a.baseUri("/api/oauth2/authorization"))
                    .redirectionEndpoint(r -> r.baseUri("/api/login/oauth2/code/*"))
                    .successHandler(oauthHandlers)
                    .failureHandler(oauthHandlers));
        }
        http
                // Access Token 은 Authorization 헤더로만 받으므로 CSRF 공격 대상이 아님.
                // Refresh Token 쿠키는 SameSite=Lax + Path=/api/auth 로 제한해서 보호한다 (다른 사이트의 POST 에는 전송되지 않음).
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 스트리밍(SSE) 응답이 끝날 때의 비동기 재진입: 인증은 처음 요청에서 이미 끝났다
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        // 인증/문서/헬스체크
                        .requestMatchers("/api/auth/**", "/api/oauth2/**", "/api/login/oauth2/**").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/actuator/health/**").permitAll()
                        // 지표 수집(Prometheus·부하 테스트)용. 백엔드 포트는 docker 내부에만 열려 있고(expose),
                        // 바깥 경로(Caddy → Nginx)는 /api 만 넘기며 Caddy 가 /actuator* 를 404 로 막는다
                        .requestMatchers("/actuator/prometheus").permitAll()
                        // 로그인한 사람 기준으로 보여주는 목록은 인증 필요 (아래 GET 공개 규칙보다 먼저 선언)
                        .requestMatchers("/api/studies/me", "/api/studies/recruiting", "/api/studies/recommended").authenticated()
                        // 스터디 둘러보기, 카테고리, 랭킹은 비로그인도 조회 가능
                        .requestMatchers(HttpMethod.GET, "/api/categories", "/api/rankings/**", "/api/invites/*", "/api/presence").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/studies", "/api/studies/{id}", "/api/studies/{id}/members").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(authenticationEntryPoint()))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()));
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // 기본 bcrypt. (기존 코드는 비밀번호를 평문으로 저장했음)
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(AppProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(properties.cors().allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true); // refresh 쿠키 전송용
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    private AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, ex) -> ProblemJsonWriter.write(response, ErrorCode.AUTH_REQUIRED);
    }

    private AccessDeniedHandler accessDeniedHandler() {
        return (request, response, ex) -> ProblemJsonWriter.write(response, ErrorCode.ACCESS_DENIED);
    }
}
