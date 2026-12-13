package com.studyon.push;

import com.studyon.flashcard.domain.FlashcardRepository;
import com.studyon.studylog.domain.LogTime;
import com.studyon.studylog.domain.StudyLogRepository;
import com.studyon.studylog.service.StreakCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * 저녁 9시 리마인더 (푸시를 켠 회원에게만, 앱 안 알림은 만들지 않음).
 * - 연속 기록이 있는데 오늘 아직 10분도 안 했으면: "오늘 끊길 수 있어요"
 * - 그게 아니어도 복습 카드가 5장 이상 쌓였으면: "복습 카드 N장"
 * 오늘 이미 공부했으면 아무것도 보내지 않는다 (귀찮게 하지 않기).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StudyReminder {

    static final long STREAK_MIN_SECONDS = 10 * 60;
    static final int LOOKBACK_DAYS = 60;
    static final int DUE_CARDS_THRESHOLD = 5;

    private final PushService pushService;
    private final StudyLogRepository studyLogRepository;
    private final FlashcardRepository flashcardRepository;
    private final Clock clock;

    @Scheduled(cron = "0 0 21 * * *", zone = "Asia/Seoul")
    public void remind() {
        LocalDate today = LocalDate.now(clock);
        Map<Long, PushMessage> messages = new HashMap<>();
        for (Long memberId : pushService.subscribedMemberIds()) {
            message(memberId, today).ifPresent(m -> messages.put(memberId, m));
        }
        int delivered = messages.isEmpty() ? 0 : pushService.sendNow(messages);
        log.info("study_reminder members={} delivered={}", messages.size(), delivered);
    }

    Optional<PushMessage> message(Long memberId, LocalDate today) {
        LocalDate from = today.minusDays(LOOKBACK_DAYS - 1L);
        Map<LocalDate, Long> secondsByDay = new TreeMap<>();
        for (LogTime row : studyLogRepository.findLogTimes(memberId, from.atStartOfDay())) {
            secondsByDay.merge(row.startedAt().toLocalDate(), row.focusSeconds().longValue(), Long::sum);
        }
        long dueCards = flashcardRepository.countByMemberIdAndDueAtLessThanEqual(memberId, LocalDateTime.now(clock));
        return compose(secondsByDay, from, today, dueCards);
    }

    /** 순수 판단 로직 (테스트용으로 분리) */
    static Optional<PushMessage> compose(Map<LocalDate, Long> secondsByDay, LocalDate from, LocalDate today, long dueCards) {
        if (secondsByDay.getOrDefault(today, 0L) >= STREAK_MIN_SECONDS) {
            return Optional.empty();
        }
        int streak = StreakCalculator.calculate(secondsByDay, from, today, STREAK_MIN_SECONDS).current();
        String cards = dueCards > 0 ? " 복습 카드 " + dueCards + "장도 기다려요." : "";
        if (streak >= 1) {
            return Optional.of(new PushMessage("🔥 " + streak + "일 연속 기록이 오늘 끊길 수 있어요",
                    "10분만 공부해도 이어져요." + cards, "/focus", "reminder"));
        }
        if (dueCards >= DUE_CARDS_THRESHOLD) {
            return Optional.of(new PushMessage("🔁 복습 카드 " + dueCards + "장이 기다려요",
                    "잊어버리기 전에 5분만 훑어봐요.", "/review", "reminder"));
        }
        return Optional.empty();
    }
}
