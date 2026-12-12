package com.studyon.ai;

import com.studyon.global.config.AppProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 회원당 하루 AI 호출 한도.
 * 무료 API 한도를 몇 명이 다 써버리지 않도록, 한도를 넘으면 AI 대신 오프라인(규칙 기반) 방식으로 대체하게 한다.
 */
@Service
public class AiQuota {

    private final AiUsageRepository repository;
    private final GeminiClient gemini;
    private final Clock clock;
    private final int dailyLimit;

    public AiQuota(AiUsageRepository repository, GeminiClient gemini, Clock clock, AppProperties properties) {
        this.repository = repository;
        this.gemini = gemini;
        this.clock = clock;
        this.dailyLimit = properties.ai().dailyLimitPerMember();
    }

    public record Status(boolean aiAvailable, long usedToday, int dailyLimit) {
        public long remaining() {
            return Math.max(0, dailyLimit - usedToday);
        }
    }

    public Status status(Long memberId) {
        long used = repository.countByMemberIdAndCreatedAtGreaterThanEqual(memberId, LocalDate.now(clock).atStartOfDay());
        return new Status(gemini.enabled(), used, dailyLimit);
    }

    /** AI 를 써도 되면 사용 기록을 남기고 true. 키가 없거나 한도를 넘으면 false */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean tryAcquire(Long memberId, String feature) {
        if (!gemini.enabled()) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (repository.countByMemberIdAndCreatedAtGreaterThanEqual(memberId, now.toLocalDate().atStartOfDay()) >= dailyLimit) {
            return false;
        }
        repository.save(new AiUsage(memberId, feature, now));
        return true;
    }
}
