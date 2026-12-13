package com.studyon.planner;


import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 앞으로 7일 학습 계획 (규칙 기반, 스프링 없이 테스트 가능한 순수 함수).
 *
 * <p>과목마다 점수를 매겨 하루에 최대 3과목을 25분(뽀모도로) 단위로 나눈다.
 * <ul>
 *   <li>급한 시험: 시험이 가까운 과목일수록 비중을 크게 (전날 6, 3일 안 4.5, 일주일 안 3, 2주 안 2, 그 뒤 1.2, 시험 없음 0.8)</li>
 *   <li>균형: 최근 2주 동안 덜 공부한 과목은 올리고 많이 한 과목은 내린다 (0.8~1.3배 — 급한 시험을 뒤집지는 못할 만큼만)</li>
 *   <li>간격 두기: 어제 가장 많이 한 과목은 오늘 조금 내려 과목을 섞는다 (분산 학습)</li>
 *   <li>시험 단계별 할 일: 2주 넘게 남으면 개념 정리 → 문제 풀이 → 기출 → 전날 총정리</li>
 *   <li>복습 카드가 있으면 매일 15분 복습 블록</li>
 * </ul>
 */
public final class StudyPlanner {

    public static final int DAYS = 7;
    public static final int SLOT = 25;
    public static final int MAX_SUBJECTS_PER_DAY = 3;
    public static final int REVIEW_MINUTES = 15;

    private StudyPlanner() {
    }

    public enum Kind { STUDY, REVIEW, EXAM }

    public record SubjectIn(Long id, String name, String color, long recentSeconds) {
    }

    public record ExamIn(String title, LocalDate date, Long subjectId) {
    }

    public record Input(LocalDate today, int dailyMinutes, List<SubjectIn> subjects, List<ExamIn> exams, long dueCards) {
    }

    public record Block(Long subjectId, String subject, String color, int minutes, Kind kind, String task) {
        public Block withTask(String newTask) {
            return new Block(subjectId, subject, color, minutes, kind, newTask);
        }
    }

    public record Day(LocalDate date, List<Block> blocks) {
        public int studyMinutes() {
            return blocks.stream().mapToInt(Block::minutes).sum();
        }
    }

    public record Plan(LocalDate start, String headline, List<Day> days) {
    }

    public static Plan plan(Input in) {
        int budget = Math.clamp(in.dailyMinutes(), SLOT, 600);
        long totalRecent = in.subjects().stream().mapToLong(SubjectIn::recentSeconds).sum();
        List<Day> days = new ArrayList<>();
        Long yesterdayMain = null;

        for (int d = 0; d < DAYS; d++) {
            LocalDate date = in.today().plusDays(d);
            List<Block> blocks = new ArrayList<>();
            int dayBudget = budget;

            // 시험 날: 시험 블록, 그날은 다른 공부를 절반만
            for (ExamIn exam : in.exams()) {
                if (exam.date().equals(date)) {
                    SubjectIn s = subject(in, exam.subjectId()).orElse(null);
                    blocks.add(new Block(exam.subjectId(), s == null ? exam.title() : s.name(), s == null ? null : s.color(),
                            0, Kind.EXAM, "시험: " + exam.title() + " — 화이팅!"));
                    dayBudget = budget / 2;
                }
            }
            if (in.dueCards() > 0 && dayBudget >= SLOT + REVIEW_MINUTES) {
                blocks.add(new Block(null, "복습 카드", null, REVIEW_MINUTES, Kind.REVIEW,
                        d == 0 ? "오늘 복습할 카드 " + in.dueCards() + "장" : "복습 카드 정리"));
                dayBudget -= REVIEW_MINUTES;
            }

            if (in.subjects().isEmpty()) {
                blocks.add(new Block(null, "공부", null, roundSlots(dayBudget), Kind.STUDY, "과목을 추가하면 과목별로 나눠 드려요"));
                days.add(new Day(date, List.copyOf(blocks)));
                continue;
            }

            // 과목 점수
            Map<Long, Double> score = new HashMap<>();
            double sumUrgency = 0;
            Map<Long, Double> urgency = new HashMap<>();
            for (SubjectIn s : in.subjects()) {
                double u = nextExam(in, s.id(), date).map(e -> urgency(daysBetween(date, e.date()))).orElse(0.8);
                // 시험 당일인 과목은 그날 따로 공부하지 않는다
                if (nextExam(in, s.id(), date).filter(e -> e.date().equals(date)).isPresent()) {
                    u = 0;
                }
                urgency.put(s.id(), u);
                sumUrgency += u;
            }
            for (SubjectIn s : in.subjects()) {
                double u = urgency.get(s.id());
                if (u == 0) {
                    continue;
                }
                double target = sumUrgency == 0 ? 0 : u / sumUrgency;
                double share = totalRecent == 0 ? target : (double) s.recentSeconds() / totalRecent;
                double balance = Math.clamp(1 + 0.6 * (target - share), 0.8, 1.3);
                double spacing = s.id().equals(yesterdayMain) ? 0.75 : 1.0;
                score.put(s.id(), u * balance * spacing);
            }

            List<SubjectIn> picked = in.subjects().stream()
                    .filter(s -> score.containsKey(s.id()))
                    .sorted(Comparator.comparingDouble((SubjectIn s) -> score.get(s.id())).reversed())
                    .limit(Math.max(1, Math.min(MAX_SUBJECTS_PER_DAY, dayBudget / SLOT)))
                    .toList();
            double pickedSum = picked.stream().mapToDouble(s -> score.get(s.id())).sum();
            List<Integer> minutes = allocate(dayBudget, picked.stream().map(s -> score.get(s.id()) / pickedSum).toList());
            for (int i = 0; i < picked.size(); i++) {
                if (minutes.get(i) <= 0) {
                    continue;
                }
                SubjectIn s = picked.get(i);
                blocks.add(new Block(s.id(), s.name(), s.color(), minutes.get(i), Kind.STUDY, task(in, s.id(), date)));
            }
            yesterdayMain = picked.isEmpty() ? null : picked.getFirst().id();
            days.add(new Day(date, List.copyOf(blocks)));
        }
        return new Plan(in.today(), headline(in, days), List.copyOf(days));
    }

    /** 비율대로 25분 단위로 나누되 합이 예산을 넘지 않게 (가장 큰 몫부터 조정) */
    static List<Integer> allocate(int budget, List<Double> ratios) {
        int slots = Math.max(1, budget / SLOT);
        int n = ratios.size();
        int[] given = new int[n];
        double[] remainder = new double[n];
        int used = 0;
        for (int i = 0; i < n; i++) {
            double exact = ratios.get(i) * slots;
            given[i] = Math.max(1, (int) Math.floor(exact));
            remainder[i] = exact - Math.floor(exact);
            used += given[i];
        }
        // 넘치면 가장 많이 받은 곳에서 빼고, 남으면 나머지가 큰 순서로 더한다
        while (used > slots) {
            int max = 0;
            for (int i = 1; i < n; i++) {
                if (given[i] > given[max]) {
                    max = i;
                }
            }
            if (given[max] <= 1) {
                break;
            }
            given[max]--;
            used--;
        }
        while (used < slots && n > 0) {
            int best = 0;
            for (int i = 1; i < n; i++) {
                if (remainder[i] > remainder[best]) {
                    best = i;
                }
            }
            given[best]++;
            remainder[best] = -1;
            used++;
            if (java.util.Arrays.stream(remainder).allMatch(r -> r < 0)) {
                java.util.Arrays.fill(remainder, 0);
                remainder[0] = 1; // 그래도 남으면 1순위 과목에
            }
        }
        List<Integer> result = new ArrayList<>();
        for (int g : given) {
            result.add(g * SLOT);
        }
        return result;
    }

    private static int roundSlots(int minutes) {
        return Math.max(SLOT, minutes / SLOT * SLOT);
    }

    static double urgency(long daysLeft) {
        if (daysLeft <= 1) {
            return 6;
        }
        if (daysLeft <= 3) {
            return 4.5;
        }
        if (daysLeft <= 7) {
            return 3;
        }
        if (daysLeft <= 14) {
            return 2;
        }
        return 1.2;
    }

    static String task(Input in, Long subjectId, LocalDate date) {
        return nextExam(in, subjectId, date).map(e -> {
            long left = daysBetween(date, e.date());
            if (left <= 1) {
                return "총정리 · 틀렸던 문제 다시 보기";
            }
            if (left <= 6) {
                return "기출·실전 문제 풀이 (D-" + left + ")";
            }
            if (left <= 14) {
                return "문제 풀이로 약한 부분 찾기";
            }
            return "개념 정리 · 요약 노트 만들기";
        }).orElse("진도 나가기 · 지난 내용 복습");
    }

    private static Optional<ExamIn> nextExam(Input in, Long subjectId, LocalDate from) {
        return in.exams().stream()
                .filter(e -> subjectId != null && subjectId.equals(e.subjectId()) && !e.date().isBefore(from))
                .min(Comparator.comparing(ExamIn::date));
    }

    private static Optional<SubjectIn> subject(Input in, Long id) {
        return id == null ? Optional.empty() : in.subjects().stream().filter(s -> s.id().equals(id)).findFirst();
    }

    private static long daysBetween(LocalDate a, LocalDate b) {
        return ChronoUnit.DAYS.between(a, b);
    }

    private static String headline(Input in, List<Day> days) {
        Map<String, Integer> bySubject = new HashMap<>();
        int total = 0;
        for (Day day : days) {
            for (Block b : day.blocks()) {
                if (b.kind() == Kind.STUDY && b.subjectId() != null) {
                    bySubject.merge(b.subject(), b.minutes(), Integer::sum);
                    total += b.minutes();
                }
            }
        }
        int sum = total;
        String mix = bySubject.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(3)
                .map(e -> e.getKey() + " " + Math.round(e.getValue() * 100.0 / sum) + "%")
                .reduce((a, b) -> a + " · " + b)
                .orElse("");
        Optional<ExamIn> next = in.exams().stream().filter(e -> !e.date().isBefore(in.today()))
                .min(Comparator.comparing(ExamIn::date));
        if (mix.isEmpty()) {
            return "과목을 추가하면 시험 일정에 맞춰 과목별로 나눠 드려요.";
        }
        return next.map(e -> {
            long left = daysBetween(in.today(), e.date());
            return e.title() + (left == 0 ? " 오늘!" : " D-" + left) + " — 이번 주는 " + mix + " 비중으로 짰어요.";
        }).orElse("시험 일정이 없어 과목을 고르게 나누고, 최근에 덜 한 과목을 먼저 배치했어요: " + mix);
    }
}
