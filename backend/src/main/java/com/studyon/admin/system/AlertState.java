package com.studyon.admin.system;

import com.studyon.admin.system.AlertRules.Rule;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 같은 장애로 알림이 쏟아지지 않게: 처음 울릴 때 1번, 계속되면 1시간마다 1번, 풀리면 "해소" 1번.
 * (스레드 하나(스케줄러)에서만 부른다)
 */
public class AlertState {

    static final Duration REPEAT = Duration.ofHours(1);

    public enum Kind { FIRED, STILL_FIRING, RESOLVED }

    public record Change(Kind kind, Rule rule, String detail, LocalDateTime since) {
    }

    private final Map<Rule, LocalDateTime> since = new EnumMap<>(Rule.class);
    private final Map<Rule, LocalDateTime> lastSent = new EnumMap<>(Rule.class);

    public List<Change> update(Map<Rule, String> firing, LocalDateTime now) {
        List<Change> changes = new ArrayList<>();
        for (Map.Entry<Rule, String> e : firing.entrySet()) {
            Rule rule = e.getKey();
            if (!since.containsKey(rule)) {
                since.put(rule, now);
                lastSent.put(rule, now);
                changes.add(new Change(Kind.FIRED, rule, e.getValue(), now));
            } else if (!lastSent.get(rule).plus(REPEAT).isAfter(now)) {
                lastSent.put(rule, now);
                changes.add(new Change(Kind.STILL_FIRING, rule, e.getValue(), since.get(rule)));
            }
        }
        for (Rule rule : List.copyOf(since.keySet())) {
            if (!firing.containsKey(rule)) {
                changes.add(new Change(Kind.RESOLVED, rule, null, since.remove(rule)));
                lastSent.remove(rule);
            }
        }
        return changes;
    }

    public Map<Rule, LocalDateTime> active() {
        return Map.copyOf(since);
    }
}
