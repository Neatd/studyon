package com.studyon.admin.product;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;

/**
 * 회원 활동을 (회원, 날짜, 기능)당 한 줄만 남긴다. 같은 날 두 번째부터는 메모리에서 걸러 DB 에 가지 않는다
 * → 요청이 아무리 많아도 쓰기는 "활성 회원 수 × 쓴 기능 수"번/일.
 * 기록에 실패해도 사용자의 요청은 그대로 진행한다 (지표가 조금 덜 세어질 뿐).
 */
@Slf4j
@Component
public class ActivityTracker {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    /** 서버가 여러 대이거나 재시작해도 PK 가 중복을 막으므로, 이 캐시는 DB 쓰기를 줄이는 용도일 뿐 */
    private final Cache<String, Boolean> seen = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(26))
            .maximumSize(200_000)
            .build();

    public ActivityTracker(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public void record(Long memberId, ActivityFeature feature) {
        if (memberId == null || feature == null) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        String key = memberId + ":" + today + ":" + feature.name();
        if (seen.getIfPresent(key) != null) {
            return;
        }
        try {
            jdbc.update("insert into member_activity (member_id, active_on, feature) values (?, ?, ?)",
                    memberId, today, feature.name());
        } catch (DuplicateKeyException alreadyRecorded) {
            // 다른 서버·재시작 전의 이 서버가 이미 기록함
        } catch (DataAccessException e) {
            log.debug("활동 기록 실패 member={} feature={}: {}", memberId, feature, e.getMessage());
            return; // 다음 요청에서 다시 시도
        }
        seen.put(key, Boolean.TRUE);
    }
}
