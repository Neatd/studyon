package com.studyon.global.web;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * 고정 윈도우(1분) 방식의 메모리 요청 수 제한기.
 *
 * 서버가 한 대라서 메모리로 충분하다. 서버를 여러 대로 늘리면 Redis 같은 공유 저장소로 옮겨야 한다.
 * 오래된 키는 주기적으로 정리해서 메모리가 계속 늘지 않게 한다.
 */
public class RateLimiter {

    private static final long WINDOW_MS = 60_000;
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final LongSupplier clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimiter(LongSupplier clockMillis) {
        this.clock = clockMillis;
    }

    /** 결과: 허용 여부와, 거절된 경우 몇 초 뒤에 다시 시도하면 되는지 */
    public record Decision(boolean allowed, long retryAfterSeconds) {
    }

    public Decision tryAcquire(String key, int limitPerMinute) {
        long now = clock.getAsLong();
        long windowStart = now - (now % WINDOW_MS);
        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.values().removeIf(w -> w.start < windowStart);
        }
        Window window = windows.compute(key, (k, w) -> (w == null || w.start != windowStart) ? new Window(windowStart) : w);
        int count;
        synchronized (window) {
            count = ++window.count;
        }
        if (count <= limitPerMinute) {
            return new Decision(true, 0);
        }
        long retryAfter = Math.max(1, (windowStart + WINDOW_MS - now + 999) / 1000);
        return new Decision(false, retryAfter);
    }

    int trackedKeys() {
        return windows.size();
    }

    private static final class Window {
        final long start;
        int count;

        Window(long start) {
            this.start = start;
        }
    }
}
