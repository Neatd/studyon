package com.studyon.admin.system;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.CountAtBucket;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 운영자 화면의 "시스템 상태": 별도 모니터링 서버(Prometheus·Grafana) 없이 앱 안에서 지표를 1분마다 찍어
 * 최근 24시간을 메모리에 들고 있는다 (1440개 × 작은 record = 수백 KB).
 * 2GB 서버 한 대에 Grafana 까지 올리기엔 메모리가 아까워서 고른 방식이고, 여러 대가 되면
 * deploy/monitoring 의 Prometheus + Grafana 로 옮긴다. 원본 지표는 계속 /actuator/prometheus 에도 나간다.
 */
@Component
@RequiredArgsConstructor
public class SystemMonitor {

    public static final int KEEP_MINUTES = 24 * 60;
    /** 응답 시간 목표 (SLO): application.yml 의 management.metrics.distribution.slo 와 같은 값 */
    static final Duration SLO = Duration.ofMillis(300);

    private final MeterRegistry registry;
    private final Clock clock;
    private final Deque<Sample> samples = new ArrayDeque<>();
    private Totals previous;

    /** 1분 동안의 변화량 + 그 순간의 상태 */
    public record Sample(LocalDateTime at, long requests, long serverErrors, long clientErrors, Integer meanMs,
                         Integer withinSloPercent, int heapUsedMb, int cpuPercent, int dbActive, int dbPending,
                         long aiCalls, long aiFailures, long loginFailures, long rateLimited) {
    }

    public record Endpoint(String method, String uri, long requests, long serverErrors, long clientErrors, int meanMs,
                           int maxMs, Integer withinSloPercent) {
    }

    public record CacheStat(String name, long hits, long misses, Integer hitPercent) {
    }

    public record Current(LocalDateTime at, long uptimeMinutes, int heapUsedMb, int heapMaxMb, int cpuPercent,
                          int threads, long gcPauses, long gcPauseMs, int dbActive, int dbIdle, int dbPending, int dbMax,
                          long requests, long serverErrors, Integer withinSloPercent, int sloMs) {
    }

    public record Snapshot(Current current, List<Sample> samples, List<Endpoint> endpoints, List<CacheStat> caches,
                           Map<String, Long> ai, Map<String, Long> logins) {
    }

    /** 누적값 (Micrometer 의 카운터·타이머는 시작부터 쌓이므로 1분 전과의 차이를 낸다) */
    record Totals(long requests, long serverErrors, long clientErrors, double totalMs, long withinSlo,
                  long aiCalls, long aiFailures, long loginFailures, long rateLimited) {
    }

    @Scheduled(fixedRate = 60_000, initialDelay = 60_000)
    public void sample() {
        Totals now = totals();
        synchronized (samples) {
            if (previous != null) {
                long req = now.requests() - previous.requests();
                samples.addLast(new Sample(LocalDateTime.now(clock).withSecond(0).withNano(0), req,
                        now.serverErrors() - previous.serverErrors(), now.clientErrors() - previous.clientErrors(),
                        req == 0 ? null : (int) Math.round((now.totalMs() - previous.totalMs()) / req),
                        req == 0 ? null : (int) ((now.withinSlo() - previous.withinSlo()) * 100 / req),
                        heapUsedMb(), cpuPercent(), (int) gauge("hikaricp.connections.active"), (int) gauge("hikaricp.connections.pending"),
                        now.aiCalls() - previous.aiCalls(), now.aiFailures() - previous.aiFailures(),
                        now.loginFailures() - previous.loginFailures(), now.rateLimited() - previous.rateLimited()));
                while (samples.size() > KEEP_MINUTES) {
                    samples.removeFirst();
                }
            }
            previous = now;
        }
    }

    /** 알림 규칙용: 최근 n 개 샘플 (시간순) */
    public List<Sample> recent(int n) {
        synchronized (samples) {
            List<Sample> all = new ArrayList<>(samples);
            return all.subList(Math.max(0, all.size() - n), all.size());
        }
    }

    public int heapMaxMb() {
        return (int) (sumGauge("jvm.memory.max", "area", "heap") / 1024 / 1024);
    }

    /** minutes: 최근 몇 분 (60·360·1440). 그래프가 너무 촘촘하지 않게 최대 120개로 묶는다 */
    public Snapshot snapshot(int minutes) {
        List<Sample> recent;
        synchronized (samples) {
            recent = new ArrayList<>(samples);
        }
        recent = recent.subList(Math.max(0, recent.size() - minutes), recent.size());
        Totals totals = totals();
        long withinSloPercent = totals.requests() == 0 ? -1 : totals.withinSlo() * 100 / totals.requests();
        Current current = new Current(LocalDateTime.now(clock), ManagementFactory.getRuntimeMXBean().getUptime() / 60_000,
                heapUsedMb(), (int) (sumGauge("jvm.memory.max", "area", "heap") / 1024 / 1024), cpuPercent(),
                (int) gauge("jvm.threads.live"), gcPauses(), gcPauseMs(),
                (int) gauge("hikaricp.connections.active"), (int) gauge("hikaricp.connections.idle"),
                (int) gauge("hikaricp.connections.pending"), (int) gauge("hikaricp.connections.max"),
                totals.requests(), totals.serverErrors(), withinSloPercent < 0 ? null : (int) withinSloPercent, (int) SLO.toMillis());
        return new Snapshot(current, downsample(recent, 120), endpoints(), caches(), ai(), logins());
    }

    // ── 집계 ──

    private Collection<Timer> httpTimers() {
        return registry.find("http.server.requests").timers().stream()
                .filter(t -> !String.valueOf(t.getId().getTag("uri")).startsWith("/actuator"))
                .toList();
    }

    /** AI 답변 스트리밍(SSE)은 일부러 수 초 동안 열어 두는 연결이라 응답 시간 목표에서 뺀다 (엔드포인트 표에는 남김) */
    static boolean streaming(Timer t) {
        return String.valueOf(t.getId().getTag("uri")).endsWith("/stream");
    }

    Totals totals() {
        long requests = 0;
        long serverErrors = 0;
        long clientErrors = 0;
        double totalMs = 0;
        long withinSlo = 0;
        for (Timer t : httpTimers()) {
            if (streaming(t)) {
                continue;
            }
            requests += t.count();
            totalMs += t.totalTime(TimeUnit.MILLISECONDS);
            String status = String.valueOf(t.getId().getTag("status"));
            if (status.startsWith("5")) {
                serverErrors += t.count();
            } else if (status.startsWith("4")) {
                clientErrors += t.count();
            }
            withinSlo += withinSlo(t);
        }
        long aiCalls = 0;
        long aiFailures = 0;
        for (Timer t : registry.find("studyon.ai.call").timers()) {
            aiCalls += t.count();
            if (!"success".equals(t.getId().getTag("outcome"))) {
                aiFailures += t.count();
            }
        }
        long loginFailures = (long) registry.find("studyon.auth.login").tag("result", "failure").counters().stream()
                .mapToDouble(Counter::count).sum();
        long rateLimited = (long) registry.find("studyon.ratelimit.rejected").counters().stream().mapToDouble(Counter::count).sum();
        return new Totals(requests, serverErrors, clientErrors, totalMs, withinSlo, aiCalls, aiFailures, loginFailures, rateLimited);
    }

    /** SLO 버킷(300ms)에 들어간 요청 수. 버킷이 없으면(설정 누락) 평균으로 대신 판단하지 않고 0 */
    static long withinSlo(Timer t) {
        for (CountAtBucket b : t.takeSnapshot().histogramCounts()) {
            if (Math.abs(b.bucket(TimeUnit.MILLISECONDS) - SLO.toMillis()) < 0.5) {
                return (long) b.count();
            }
        }
        return 0;
    }

    private List<Endpoint> endpoints() {
        Map<String, long[]> counts = new LinkedHashMap<>();   // [요청, 5xx, 4xx, SLO 안]
        Map<String, double[]> times = new LinkedHashMap<>();  // [총 ms, 최대 ms]
        for (Timer t : httpTimers()) {
            String key = t.getId().getTag("method") + " " + t.getId().getTag("uri");
            long[] c = counts.computeIfAbsent(key, k -> new long[4]);
            String status = String.valueOf(t.getId().getTag("status"));
            c[0] += t.count();
            c[1] += status.startsWith("5") ? t.count() : 0;
            c[2] += status.startsWith("4") ? t.count() : 0;
            c[3] += withinSlo(t);
            double[] tm = times.computeIfAbsent(key, k -> new double[2]);
            tm[0] += t.totalTime(TimeUnit.MILLISECONDS);
            tm[1] = Math.max(tm[1], t.max(TimeUnit.MILLISECONDS));
        }
        return counts.entrySet().stream()
                .filter(e -> e.getValue()[0] > 0)
                .map(e -> {
                    String[] mu = e.getKey().split(" ", 2);
                    long[] c = e.getValue();
                    double[] tm = times.get(e.getKey());
                    return new Endpoint(mu[0], mu[1], c[0], c[1], c[2], (int) Math.round(tm[0] / c[0]), (int) Math.round(tm[1]),
                            (int) (c[3] * 100 / c[0]));
                })
                // 느린 순(평균 × 요청 수 = 서버가 그 API 에 쓴 총 시간)으로: 손볼 곳이 위에 온다
                .sorted(Comparator.comparingDouble((Endpoint e) -> (double) e.meanMs() * e.requests()).reversed())
                .limit(15)
                .toList();
    }

    private List<CacheStat> caches() {
        Map<String, long[]> byCache = new LinkedHashMap<>();
        registry.find("cache.gets").functionCounters().forEach(c -> {
            long[] v = byCache.computeIfAbsent(c.getId().getTag("cache"), k -> new long[2]);
            v[("hit".equals(c.getId().getTag("result"))) ? 0 : 1] += (long) c.count();
        });
        registry.find("cache.gets").counters().forEach(c -> {
            long[] v = byCache.computeIfAbsent(c.getId().getTag("cache"), k -> new long[2]);
            v[("hit".equals(c.getId().getTag("result"))) ? 0 : 1] += (long) c.count();
        });
        return byCache.entrySet().stream()
                .map(e -> new CacheStat(e.getKey(), e.getValue()[0], e.getValue()[1],
                        e.getValue()[0] + e.getValue()[1] == 0 ? null : (int) (e.getValue()[0] * 100 / (e.getValue()[0] + e.getValue()[1]))))
                .toList();
    }

    private Map<String, Long> ai() {
        Map<String, Long> out = new LinkedHashMap<>();
        for (Timer t : registry.find("studyon.ai.call").timers()) {
            out.merge(t.getId().getTag("feature") + "·" + t.getId().getTag("outcome"), t.count(), Long::sum);
        }
        return out;
    }

    private Map<String, Long> logins() {
        Map<String, Long> out = new LinkedHashMap<>();
        registry.find("studyon.auth.login").counters()
                .forEach(c -> out.merge(String.valueOf(c.getId().getTag("result")), (long) c.count(), Long::sum));
        return out;
    }

    private int heapUsedMb() {
        return (int) (sumGauge("jvm.memory.used", "area", "heap") / 1024 / 1024);
    }

    private int cpuPercent() {
        double v = gauge("process.cpu.usage");
        return Double.isNaN(v) ? 0 : (int) Math.round(v * 100);
    }

    private long gcPauses() {
        return registry.find("jvm.gc.pause").timers().stream().mapToLong(Timer::count).sum();
    }

    private long gcPauseMs() {
        return Math.round(registry.find("jvm.gc.pause").timers().stream().mapToDouble(t -> t.totalTime(TimeUnit.MILLISECONDS)).sum());
    }

    private double gauge(String name) {
        return registry.find(name).gauges().stream().mapToDouble(Gauge::value).filter(v -> !Double.isNaN(v)).sum();
    }

    private double sumGauge(String name, String tag, String value) {
        return registry.find(name).tag(tag, value).gauges().stream().mapToDouble(Gauge::value).filter(v -> v > 0).sum();
    }

    /** n분씩 묶어 합(요청·오류) / 평균(지연·자원)으로 줄인다 */
    static List<Sample> downsample(List<Sample> samples, int maxPoints) {
        if (samples.size() <= maxPoints) {
            return samples;
        }
        int size = (int) Math.ceil(samples.size() / (double) maxPoints);
        List<Sample> out = new ArrayList<>();
        for (int i = 0; i < samples.size(); i += size) {
            List<Sample> g = samples.subList(i, Math.min(samples.size(), i + size));
            long req = g.stream().mapToLong(Sample::requests).sum();
            double weighted = g.stream().filter(s -> s.meanMs() != null).mapToDouble(s -> (double) s.meanMs() * s.requests()).sum();
            double slo = g.stream().filter(s -> s.withinSloPercent() != null).mapToDouble(s -> (double) s.withinSloPercent() * s.requests()).sum();
            out.add(new Sample(g.get(0).at(), req, g.stream().mapToLong(Sample::serverErrors).sum(),
                    g.stream().mapToLong(Sample::clientErrors).sum(),
                    req == 0 ? null : (int) Math.round(weighted / req), req == 0 ? null : (int) Math.round(slo / req),
                    (int) g.stream().mapToInt(Sample::heapUsedMb).average().orElse(0),
                    (int) g.stream().mapToInt(Sample::cpuPercent).average().orElse(0),
                    g.stream().mapToInt(Sample::dbActive).max().orElse(0), g.stream().mapToInt(Sample::dbPending).max().orElse(0),
                    g.stream().mapToLong(Sample::aiCalls).sum(), g.stream().mapToLong(Sample::aiFailures).sum(),
                    g.stream().mapToLong(Sample::loginFailures).sum(), g.stream().mapToLong(Sample::rateLimited).sum()));
        }
        return out;
    }
}
