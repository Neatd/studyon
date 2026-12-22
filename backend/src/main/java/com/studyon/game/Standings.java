package com.studyon.game;

import com.studyon.game.Xp.Activity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 이번 주 XP 순위표. 한 번 정렬해 두고 "상위 N명"과 "내 등수"는 꺼내 쓰기만 한다.
 * 전체 리그는 회원 수만큼(수만 명) 정렬해야 해서, 요청마다 정렬하면 서버 CPU 의 대부분을 쓴다
 * (처리 한계 측정 JFR: game_me·league 가 CPU 의 60%, 대부분 정렬) → 활동 합계와 함께 60초 캐시한다 (ActivityTotals).
 * 같은 XP 는 같은 등수(1, 1, 3), 표시는 회원 번호순으로 고정.
 */
public final class Standings {

    public record Standing(Long memberId, long xp, int rank) {
    }

    private final List<Standing> ordered;
    private final Map<Long, Integer> position;
    private final Map<Long, Activity> activity;

    private Standings(List<Standing> ordered, Map<Long, Integer> position, Map<Long, Activity> activity) {
        this.ordered = ordered;
        this.position = position;
        this.activity = activity;
    }

    public static Standings of(Map<Long, Activity> activity) {
        record Row(Long memberId, long xp) {
        }
        List<Row> rows = new ArrayList<>(activity.size());
        activity.forEach((id, a) -> rows.add(new Row(id, Xp.of(a))));
        rows.sort((a, b) -> a.xp() != b.xp() ? Long.compare(b.xp(), a.xp()) : a.memberId().compareTo(b.memberId()));
        List<Standing> ordered = new ArrayList<>(rows.size());
        Map<Long, Integer> position = new HashMap<>(rows.size() * 2);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int rank = i > 0 && ordered.get(i - 1).xp() == r.xp() ? ordered.get(i - 1).rank() : i + 1;
            ordered.add(new Standing(r.memberId(), r.xp(), rank));
            position.put(r.memberId(), i);
        }
        return new Standings(Collections.unmodifiableList(ordered), Collections.unmodifiableMap(position),
                Collections.unmodifiableMap(new HashMap<>(activity)));
    }

    public int size() {
        return ordered.size();
    }

    public List<Standing> top(int n) {
        return ordered.subList(0, Math.min(n, ordered.size()));
    }

    /** 이번 주 활동이 없으면 비어 있음 */
    public Optional<Standing> find(Long memberId) {
        Integer i = position.get(memberId);
        return i == null ? Optional.empty() : Optional.of(ordered.get(i));
    }

    public Activity activityOf(Long memberId) {
        return activity.getOrDefault(memberId, Activity.NONE);
    }

    public List<Standing> all() {
        return ordered;
    }
}
