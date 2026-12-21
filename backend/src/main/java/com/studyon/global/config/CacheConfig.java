package com.studyon.global.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * 캐시 (Caffeine, 서버 메모리). 설정은 application.yml 의 spring.cache.*
 * - rankings: 비로그인 방문자도 보는 랭킹은 모든 기록을 GROUP BY 하는 가장 무거운 읽기라 60초 캐시
 * - league: 주간 리그(XP)도 이번 주 모든 회원의 집중·문제집·복습을 모으는 읽기라 같은 60초 캐시
 * 서버를 여러 대로 늘리면 Redis 캐시로 바꾸면 된다 (spring.cache.type=redis).
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching
public class CacheConfig {
}
