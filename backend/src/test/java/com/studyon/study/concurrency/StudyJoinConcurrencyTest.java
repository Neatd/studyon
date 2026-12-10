package com.studyon.study.concurrency;

import com.studyon.auth.dto.AuthDtos.SignupRequest;
import com.studyon.auth.service.AuthService;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Category;
import com.studyon.study.domain.StudyMemberRepository;
import com.studyon.study.domain.StudyRepository;
import com.studyon.study.dto.StudyDtos.StudyRequest;
import com.studyon.study.service.StudyService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 실제 MySQL 8.4 (Docker) 로 동시 가입을 검증한다.
 * H2 는 잠금 동작이 MySQL 과 달라서, 비관적 락(SELECT ... FOR UPDATE)이 정말 정원 초과를 막는지는 진짜 MySQL 에서 확인해야 한다.
 * 같은 테스트가 Flyway 마이그레이션이 MySQL 문법에서도 문제없이 적용되는지도 함께 확인한다.
 * Docker 가 없는 환경(일반 노트북)에서는 자동으로 건너뛰고, GitHub Actions 에서는 실행된다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class StudyJoinConcurrencyTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired AuthService authService;
    @Autowired StudyService studyService;
    @Autowired StudyRepository studyRepository;
    @Autowired StudyMemberRepository studyMemberRepository;

    @Test
    @DisplayName("정원 5명(스터디장 포함) 스터디에 10명이 동시에 가입해도 정확히 4명만 성공한다")
    void concurrentJoinsNeverExceedCapacity() throws Exception {
        Long leader = signup("leader");
        Long studyId = studyService.create(leader, new StudyRequest("동시성 스터디", "설명", Category.IT, 5)).id();
        List<Long> members = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            members.add(signup("m" + i));
        }

        AtomicInteger success = new AtomicInteger();
        ConcurrentLinkedQueue<ErrorCode> failures = new ConcurrentLinkedQueue<>();
        CountDownLatch ready = new CountDownLatch(members.size());
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(members.size());
        for (Long memberId : members) {
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    studyService.join(studyId, memberId);
                    success.incrementAndGet();
                } catch (BusinessException e) {
                    failures.add(e.getErrorCode());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return null;
            });
        }
        ready.await();
        start.countDown(); // 10개 스레드를 동시에 출발
        pool.shutdown();
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

        assertThat(success.get()).isEqualTo(4);
        assertThat(failures).hasSize(6).allMatch(code -> code == ErrorCode.STUDY_FULL);
        assertThat(studyRepository.findById(studyId).orElseThrow().getMemberCount()).isEqualTo(5);
        assertThat(studyMemberRepository.findByStudyIdOrderByJoinedAtAsc(studyId)).hasSize(5);
    }

    private Long signup(String name) {
        return authService.signup(SignupRequest.agreed(name + "@concurrency.test", "password1234", name + "님", Set.of())).id();
    }
}
