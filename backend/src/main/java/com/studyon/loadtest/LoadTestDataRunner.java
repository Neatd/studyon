package com.studyon.loadtest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 로컬에서 대용량 데이터로 화면·API 를 확인할 때: SPRING_PROFILES_ACTIVE=local,loadtest
 * (운영 DB 에서는 절대 켜지 않는다. 모든 계정 비밀번호는 password1234)
 */
@Slf4j
@Component
@Profile("loadtest")
@RequiredArgsConstructor
public class LoadTestDataRunner implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Value("${loadtest.members:20000}")
    private int members;
    @Value("${loadtest.studies:1000}")
    private int studies;
    @Value("${loadtest.study-logs:600000}")
    private int studyLogs;

    @Override
    public void run(ApplicationArguments args) {
        log.info("대량 데이터 생성 시작: 회원 {}, 스터디 {}, 학습 기록 {}", members, studies, studyLogs);
        BulkSeeder.Result result = new BulkSeeder(jdbc, passwordEncoder.encode("password1234"))
                .seed(members, studies, studyLogs, 60, LocalDateTime.now(clock));
        log.info("대량 데이터 생성 완료: {}", result);
    }
}
