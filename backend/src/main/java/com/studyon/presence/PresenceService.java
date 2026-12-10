package com.studyon.presence;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "지금 N명 공부 중" — 집중 타이머가 돌아가는 동안 브라우저가 30초마다 보내는 heartbeat 로 센다.
 * 90초 동안 소식이 없으면(탭을 닫음, 네트워크 끊김) 공부 중이 아닌 것으로 본다.
 * DB 에 쓰지 않는 메모리 집계라 매우 가볍다. 서버를 여러 대로 늘리면 Redis(ZSET + 만료 시각)로 옮기면 된다.
 */
@Service
public class PresenceService {

    static final Duration TIMEOUT = Duration.ofSeconds(90);

    private final Map<Long, Instant> lastSeen = new ConcurrentHashMap<>();
    private final Clock clock;

    public PresenceService(Clock clock, MeterRegistry meterRegistry) {
        this.clock = clock;
        Gauge.builder("studyon.presence.studying", this, PresenceService::studyingNow)
                .description("지금 집중 타이머를 켜고 공부 중인 사람 수")
                .register(meterRegistry);
    }

    public void heartbeat(Long memberId, boolean studying) {
        if (studying) {
            lastSeen.put(memberId, clock.instant());
        } else {
            lastSeen.remove(memberId);
        }
    }

    public int studyingNow() {
        Instant threshold = clock.instant().minus(TIMEOUT);
        return (int) lastSeen.values().stream().filter(t -> t.isAfter(threshold)).count();
    }

    public boolean isStudying(Long memberId) {
        Instant seen = lastSeen.get(memberId);
        return seen != null && seen.isAfter(clock.instant().minus(TIMEOUT));
    }

    /** 오래된 항목 정리 (메모리가 계속 늘지 않게) */
    @Scheduled(fixedDelay = 60_000)
    public void evictStale() {
        Instant threshold = clock.instant().minus(TIMEOUT);
        lastSeen.values().removeIf(t -> !t.isAfter(threshold));
    }
}
