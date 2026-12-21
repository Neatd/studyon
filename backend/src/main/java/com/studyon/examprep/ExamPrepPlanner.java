package com.studyon.examprep;

import com.studyon.quiz.mastery.ConceptMastery.Level;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 시험 대비 계획 (규칙 기반, 스프링 없이 테스트 가능한 순수 함수). 저장하지 않고 열 때마다 지금 숙련도로 다시 짠다
 * → 문제를 풀면 바로 계획이 바뀐다.
 *
 * <ul>
 *   <li>모의고사: 시험 14일·7일·3일 전 (아직 한 번도 안 봤으면 오늘). 이미 본 것을 포함해 서로 3일 넘게 떨어지게</li>
 *   <li>처음 확인: 학습 가이드의 용어 중 아직 문제로 확인 안 한 개념을 앞쪽 날부터 3개씩</li>
 *   <li>약점 문제: 숙련이 아닌 개념을 약한 순서로 하루 3개. 약점은 매일, 익히는 중은 이틀, 숙련은 6일 간격으로 다시
 *       (간격 반복). 모의고사 날은 쉬어 간다</li>
 *   <li>시험 전날: 새 문제 없이 숙련이 아닌 개념 카드로 총정리. 시험 당일: 핵심만 가볍게</li>
 *   <li>준비도: 개념 숙련도 평균 (아직 확인 안 한 개념은 40%로 계산)</li>
 * </ul>
 */
public final class ExamPrepPlanner {

    public static final int MAX_DAYS = 30;
    public static final int MOCK_QUESTIONS = 15;
    public static final int DRILL_QUESTIONS = 5;
    static final int[] MOCK_OFFSETS = {14, 7, 3};
    static final int PER_DAY = 3;
    static final int UNTESTED_PERCENT = 40;

    private ExamPrepPlanner() {
    }

    public enum Kind { MOCK_EXAM, NEW_CONCEPTS, WEAK_DRILL, CARD_REVIEW, FINAL_REVIEW, EXAM_DAY }

    public record ConceptIn(String concept, int percent, Level level, LocalDate lastSeen) {
    }

    /** date: 만든 날, taken: 풀었는지 */
    public record MockIn(int round, LocalDate date, boolean taken) {
    }

    /**
     * drilledToday: 오늘 이 노트북에서 (모의고사가 아닌) 문제를 풀었는지, reviewedToday: 오늘 복습한 카드 수
     */
    public record Input(LocalDate today, LocalDate examDate, List<ConceptIn> concepts, List<String> untested,
                        long dueCards, long reviewedToday, boolean drilledToday, List<MockIn> mocks) {
    }

    /** round: 모의고사 회차 (다른 할 일은 0) */
    public record Task(Kind kind, String title, List<String> concepts, int minutes, int round, boolean done) {
    }

    public record Day(LocalDate date, long dDay, List<Task> tasks) {
    }

    public record Plan(Integer readiness, String headline, List<Day> days) {
    }

    /** 확인한 개념이 하나도 없으면 null (진단 모의고사 먼저) */
    public static Integer readiness(List<ConceptIn> concepts, List<String> untested) {
        if (concepts.isEmpty()) {
            return null;
        }
        double sum = concepts.stream().mapToInt(ConceptIn::percent).sum() + (double) untested.size() * UNTESTED_PERCENT;
        return (int) Math.round(sum / (concepts.size() + untested.size()));
    }

    public static Plan plan(Input in) {
        long daysLeft = ChronoUnit.DAYS.between(in.today(), in.examDate());
        Integer readiness = readiness(in.concepts(), in.untested());
        if (daysLeft < 0) {
            return new Plan(readiness, "시험이 끝났어요. 수고했어요!", List.of());
        }
        TreeSet<LocalDate> mockDays = mockDays(in, daysLeft);
        int nextRound = in.mocks().stream().mapToInt(MockIn::round).max().orElse(0) + 1;
        MockIn mockToday = in.mocks().stream().filter(m -> m.date().equals(in.today()))
                .max(Comparator.comparingInt(MockIn::round)).orElse(null);

        Map<String, LocalDate> last = new HashMap<>();
        // 오늘 이미 푼 개념은 "오늘 몫을 한 것"으로 오늘 목록에 남기고(완료 표시) 내일부터 간격을 센다
        in.concepts().forEach(c -> last.put(c.concept(),
                c.lastSeen() != null && c.lastSeen().isBefore(in.today()) ? c.lastSeen() : null));
        Deque<String> untested = new ArrayDeque<>(in.untested());
        List<ConceptIn> byWeakness = in.concepts().stream().sorted(Comparator.comparingInt(ConceptIn::percent)).toList();

        List<Day> days = new ArrayList<>();
        long span = Math.min(daysLeft, MAX_DAYS - 1);
        for (int d = 0; d <= span; d++) {
            LocalDate date = in.today().plusDays(d);
            long dDay = daysLeft - d;
            boolean today = d == 0;
            List<Task> tasks = new ArrayList<>();
            if (dDay == 0) {
                List<String> core = byWeakness.stream().filter(c -> c.level() != Level.MASTERED).limit(5).map(ConceptIn::concept).toList();
                tasks.add(new Task(Kind.EXAM_DAY, "시험 당일: 새로운 건 보지 말고 핵심만 가볍게", core, 20, 0, false));
            } else if (dDay == 1) {
                List<String> review = byWeakness.stream().filter(c -> c.level() != Level.MASTERED).limit(8).map(ConceptIn::concept).toList();
                tasks.add(new Task(Kind.FINAL_REVIEW, "총정리: 헷갈리는 개념만 카드로 다시 보기 (새 문제 X)", review, 30, 0, false));
            } else {
                if (today && mockToday != null) {
                    tasks.add(new Task(Kind.MOCK_EXAM, "모의고사 " + mockToday.round() + "회 (" + MOCK_QUESTIONS + "문제)", List.of(), 25,
                            mockToday.round(), mockToday.taken()));
                } else if (mockDays.contains(date)) {
                    boolean diagnostic = in.concepts().isEmpty() && nextRound == 1;
                    tasks.add(new Task(Kind.MOCK_EXAM, (diagnostic ? "진단 " : "") + "모의고사 " + nextRound + "회 (" + MOCK_QUESTIONS + "문제)",
                            List.of(), 25, nextRound, false));
                    nextRound++;
                }
                boolean mockDay = tasks.stream().anyMatch(t -> t.kind() == Kind.MOCK_EXAM);
                if (!mockDay) {
                    List<String> fresh = new ArrayList<>();
                    while (fresh.size() < PER_DAY && !untested.isEmpty()) {
                        fresh.add(untested.poll());
                    }
                    if (!fresh.isEmpty()) {
                        tasks.add(new Task(Kind.NEW_CONCEPTS, "처음 확인하는 개념 문제 " + DRILL_QUESTIONS + "개", fresh, 15, 0,
                                today && in.drilledToday()));
                    }
                    List<String> drill = byWeakness.stream()
                            .filter(c -> due(last.get(c.concept()), c.level(), date))
                            .limit(PER_DAY).map(ConceptIn::concept).toList();
                    if (!drill.isEmpty()) {
                        drill.forEach(c -> last.put(c, date));
                        tasks.add(new Task(Kind.WEAK_DRILL, "약점 개념 문제 " + DRILL_QUESTIONS + "개", drill, 15, 0,
                                today && in.drilledToday()));
                    }
                }
            }
            if (today && (in.dueCards() > 0 || in.reviewedToday() > 0) && dDay > 1) {
                int minutes = (int) Math.clamp((in.dueCards() + 1) / 2, 5, 30);
                String title = in.dueCards() > 0 ? "복습 카드 " + in.dueCards() + "장" : "복습 카드 " + in.reviewedToday() + "장 완료";
                tasks.add(new Task(Kind.CARD_REVIEW, title, List.of(), minutes, 0, in.dueCards() == 0));
            }
            days.add(new Day(date, dDay, tasks));
        }
        return new Plan(readiness, headline(in, daysLeft, readiness), days);
    }

    /** 약점은 매일, 익히는 중은 이틀, 숙련은 6일마다 다시 */
    static boolean due(LocalDate lastSeen, Level level, LocalDate date) {
        if (lastSeen == null) {
            return true;
        }
        int interval = switch (level) {
            case WEAK -> 1;
            case LEARNING -> 2;
            case MASTERED -> 6;
        };
        return ChronoUnit.DAYS.between(lastSeen, date) >= interval;
    }

    static TreeSet<LocalDate> mockDays(Input in, long daysLeft) {
        TreeSet<LocalDate> candidates = new TreeSet<>();
        if (in.mocks().isEmpty() && daysLeft >= 2) {
            candidates.add(in.today()); // 진단
        }
        LocalDate lastMock = in.mocks().stream().map(MockIn::date).max(LocalDate::compareTo).orElse(null);
        for (int offset : MOCK_OFFSETS) {
            LocalDate date = in.examDate().minusDays(offset);
            if (date.isBefore(in.today())) {
                continue;
            }
            if (lastMock != null && ChronoUnit.DAYS.between(lastMock, date) < 3) {
                continue; // 이미 본 모의고사와 3일도 안 떨어짐
            }
            candidates.add(date);
        }
        TreeSet<LocalDate> result = new TreeSet<>();
        for (LocalDate date : candidates) {
            if (result.isEmpty() || ChronoUnit.DAYS.between(result.last(), date) >= 3) {
                result.add(date);
            }
        }
        return result;
    }

    static String headline(Input in, long daysLeft, Integer readiness) {
        if (daysLeft == 0) {
            return "오늘이 시험날이에요. 새로운 건 보지 말고 핵심만 훑고 가요!";
        }
        String d = "D-" + daysLeft;
        if (readiness == null) {
            return d + " · 진단 모의고사로 지금 실력부터 확인해요";
        }
        List<String> weak = in.concepts().stream().filter(c -> c.level() == Level.WEAK)
                .sorted(Comparator.comparingInt(ConceptIn::percent)).map(ConceptIn::concept).toList();
        String next;
        if (!weak.isEmpty()) {
            next = "약점 " + weak.size() + "개(" + String.join(", ", weak.subList(0, Math.min(2, weak.size())))
                    + (weak.size() > 2 ? " 등" : "") + ")부터 잡아요";
        } else if (in.concepts().stream().anyMatch(c -> c.level() == Level.LEARNING)) {
            next = "익히는 중인 개념을 굳히면 돼요";
        } else if (!in.untested().isEmpty()) {
            next = "아직 확인 안 한 개념 " + in.untested().size() + "개를 풀어 봐요";
        } else {
            next = "모두 숙련! 모의고사로 실전 감각을 유지해요";
        }
        return d + " · 준비도 " + readiness + "% · " + next;
    }
}
