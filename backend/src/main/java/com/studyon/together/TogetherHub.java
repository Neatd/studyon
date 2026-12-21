package com.studyon.together;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 함께 집중 방에 "지금 들어와 있는" 사람들 (SSE 연결 = 브라우저 탭 하나).
 * DB 에 쓰지 않는 메모리 상태라 서버가 재시작되면 비지만, 브라우저가 곧바로 다시 연결하므로 몇 초 안에 채워진다.
 * 서버를 여러 대로 늘리면 연결은 각 서버에 두고, 상태 변경 알림만 Redis Pub/Sub 으로 나누면 된다 (ARCHITECTURE.md ADR 13).
 */
@Component
@RequiredArgsConstructor
public class TogetherHub {

    static final Duration TIMEOUT = Duration.ofMinutes(30); // 끝나면 브라우저가 다시 연결한다
    static final int MAX_CONNECTIONS_PER_MEMBER = 5;

    /** 방 안의 사람이 바뀌었다 → TogetherService 가 새 상태를 모두에게 보낸다 */
    public record RoomChanged(Long studyId) {
    }

    public record Presence(Long memberId, String nickname, boolean away, Instant joinedAt) {
    }

    private record Connection(Long memberId, String nickname, SseEmitter emitter, Instant since) {
    }

    private final Map<Long, Set<Connection>> rooms = new ConcurrentHashMap<>();
    private final Map<Long, Set<Long>> away = new ConcurrentHashMap<>();
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private volatile boolean closing;

    public SseEmitter open(Long studyId, Long memberId, String nickname) {
        SseEmitter emitter = new SseEmitter(TIMEOUT.toMillis());
        Connection connection = new Connection(memberId, nickname, emitter, clock.instant());
        // 탭을 계속 새로 여는 경우를 대비해 한 사람의 연결 수를 제한 (오래된 것부터 닫음)
        List<Connection> mine = rooms.getOrDefault(studyId, Set.of()).stream()
                .filter(c -> c.memberId().equals(memberId))
                .sorted(Comparator.comparing(Connection::since))
                .toList();
        for (int i = 0; i <= mine.size() - MAX_CONNECTIONS_PER_MEMBER; i++) {
            rooms.getOrDefault(studyId, Set.of()).remove(mine.get(i));
            mine.get(i).emitter().complete();
        }
        // compute 는 키 단위로 원자적이라, 빈 방을 치우는 ping() 과 겹쳐도 연결을 잃지 않는다
        rooms.compute(studyId, (id, room) -> {
            Set<Connection> target = room != null ? room : ConcurrentHashMap.newKeySet();
            target.add(connection);
            return target;
        });
        Runnable leave = () -> leave(studyId, connection);
        emitter.onCompletion(leave);
        emitter.onTimeout(leave);
        emitter.onError(e -> leave.run());
        events.publishEvent(new RoomChanged(studyId));
        return emitter;
    }

    private void leave(Long studyId, Connection connection) {
        Set<Connection> room = rooms.get(studyId);
        if (room == null || !room.remove(connection)) {
            return;
        }
        if (!isHere(studyId, connection.memberId())) {
            Set<Long> awaySet = away.get(studyId);
            if (awaySet != null) {
                awaySet.remove(connection.memberId());
            }
        }
        if (!closing) {
            events.publishEvent(new RoomChanged(studyId));
        }
    }

    public boolean isHere(Long studyId, Long memberId) {
        return rooms.getOrDefault(studyId, Set.of()).stream().anyMatch(c -> c.memberId().equals(memberId));
    }

    /** 방에 있을 때만 바뀐다 */
    public boolean setAway(Long studyId, Long memberId, boolean value) {
        if (!isHere(studyId, memberId)) {
            return false;
        }
        Set<Long> awaySet = away.computeIfAbsent(studyId, id -> ConcurrentHashMap.newKeySet());
        boolean changed = value ? awaySet.add(memberId) : awaySet.remove(memberId);
        if (changed) {
            events.publishEvent(new RoomChanged(studyId));
        }
        return true;
    }

    /** 한 사람이 탭을 여러 개 열어도 한 줄. 먼저 들어온 순서 */
    public List<Presence> presence(Long studyId) {
        Map<Long, Presence> byMember = new LinkedHashMap<>();
        Set<Long> awaySet = away.getOrDefault(studyId, Set.of());
        rooms.getOrDefault(studyId, Set.of()).stream()
                .sorted(Comparator.comparing(Connection::since))
                .forEach(c -> byMember.putIfAbsent(c.memberId(),
                        new Presence(c.memberId(), c.nickname(), awaySet.contains(c.memberId()), c.since())));
        return new ArrayList<>(byMember.values());
    }

    public void send(Long studyId, String event, Object data) {
        for (Connection c : rooms.getOrDefault(studyId, Set.of())) {
            trySend(studyId, c, SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
        }
    }

    /** 프록시가 조용한 연결을 끊지 않게, 그리고 떠난 탭을 찾아내려고 25초마다 주석 한 줄 */
    @Scheduled(fixedRate = 25_000)
    public void ping() {
        for (Long studyId : List.copyOf(rooms.keySet())) {
            for (Connection c : rooms.getOrDefault(studyId, Set.of())) {
                trySend(studyId, c, SseEmitter.event().comment("ping"));
            }
            rooms.computeIfPresent(studyId, (id, room) -> room.isEmpty() ? null : room);
        }
    }

    /** 배포로 서버가 내려갈 때 연결을 먼저 닫는다. 열린 채로 두면 graceful shutdown 이 20초를 다 기다린다 */
    @EventListener(ContextClosedEvent.class)
    public void closeAll() {
        closing = true;
        rooms.values().forEach(room -> room.forEach(c -> c.emitter().complete()));
    }

    /** 보내지 못하면 떠난 것으로 보고 정리한다 (다른 사람에게는 leave 가 새 상태를 알린다) */
    private void trySend(Long studyId, Connection c, SseEmitter.SseEventBuilder event) {
        try {
            c.emitter().send(event);
        } catch (IOException | IllegalStateException e) {
            leave(studyId, c);
            try {
                c.emitter().completeWithError(e);
            } catch (IllegalStateException ignored) {
                // 이미 끝난 연결
            }
        }
    }
}
