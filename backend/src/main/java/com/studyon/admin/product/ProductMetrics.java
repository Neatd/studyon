package com.studyon.admin.product;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 제품 지표 계산 (DB 없이, 가입일과 활동 기록만으로). 정의는 화면과 docs/PRODUCT_METRICS.md 에 같은 말로 적는다.
 *
 * <ul>
 *   <li>활성: 그날 무엇이든 요청한 회원 (VISIT)</li>
 *   <li>퍼널: 2주를 다 지낸 가입자(14~41일 전 가입)만 → 7일 안에 첫 집중 → 가입 다음 날~6일 사이 다시 옴 → 2주차(7~13일)에도 옴</li>
 *   <li>재방문표: 가입한 주(월요일 시작)별로, k주 뒤 그 주에 한 번이라도 온 비율. 아직 안 온 주는 비움, 진행 중인 주는 표시</li>
 * </ul>
 */
public final class ProductMetrics {

    public static final int COHORT_WEEKS = 8;
    public static final int SERIES_DAYS = 28;
    static final int FUNNEL_FROM_DAYS_AGO = 41;
    static final int FUNNEL_TO_DAYS_AGO = 14;

    private ProductMetrics() {
    }

    public record Activity(long memberId, LocalDate day, ActivityFeature feature) {
    }

    public record Signup(long memberId, LocalDate day) {
    }

    public record Overview(long dau, long wau, long mau, double stickiness) {
    }

    public record DayPoint(LocalDate date, long active, long newcomers) {
    }

    public record FunnelStep(String key, String label, long members, double rate) {
    }

    public record Funnel(LocalDate from, LocalDate to, List<FunnelStep> steps) {
    }

    /** rates[k] = k주 뒤 재방문 비율, 아직 그 주가 오지 않았으면 null */
    public record Cohort(LocalDate weekStart, long size, List<Double> rates, int partialWeek) {
    }

    public record FeatureUse(ActivityFeature feature, String label, long members, double share, long previousMembers) {
    }

    public record Report(LocalDate today, Overview overview, List<DayPoint> daily, Funnel funnel,
                         List<Cohort> cohorts, List<FeatureUse> features) {
    }

    /** 필요한 기록의 시작일: 가장 오래된 재방문표 주의 월요일 (퍼널 41일 전보다 이르다) */
    public static LocalDate since(LocalDate today) {
        LocalDate oldestCohort = weekStart(today).minusWeeks(COHORT_WEEKS - 1L);
        LocalDate funnel = today.minusDays(FUNNEL_FROM_DAYS_AGO);
        return oldestCohort.isBefore(funnel) ? oldestCohort : funnel;
    }

    public static Report compute(LocalDate today, Collection<Signup> signups, Collection<Activity> activities) {
        Map<Long, Set<LocalDate>> visits = new HashMap<>();
        Map<Long, Map<ActivityFeature, LocalDate>> firstUse = new HashMap<>();
        Map<LocalDate, Set<Long>> activeByDay = new HashMap<>();
        Map<ActivityFeature, Set<Long>> last7 = new EnumMap<>(ActivityFeature.class);
        Map<ActivityFeature, Set<Long>> prev7 = new EnumMap<>(ActivityFeature.class);
        LocalDate week = today.minusDays(6);
        LocalDate prevWeek = today.minusDays(13);

        for (Activity a : activities) {
            if (a.day().isAfter(today)) {
                continue;
            }
            if (a.feature() == ActivityFeature.VISIT) {
                visits.computeIfAbsent(a.memberId(), k -> new HashSet<>()).add(a.day());
                activeByDay.computeIfAbsent(a.day(), k -> new HashSet<>()).add(a.memberId());
            } else {
                firstUse.computeIfAbsent(a.memberId(), k -> new EnumMap<>(ActivityFeature.class))
                        .merge(a.feature(), a.day(), (x, y) -> x.isBefore(y) ? x : y);
                if (!a.day().isBefore(week)) {
                    last7.computeIfAbsent(a.feature(), k -> new HashSet<>()).add(a.memberId());
                } else if (!a.day().isBefore(prevWeek)) {
                    prev7.computeIfAbsent(a.feature(), k -> new HashSet<>()).add(a.memberId());
                }
            }
        }

        Map<LocalDate, Long> newcomersByDay = new HashMap<>();
        for (Signup s : signups) {
            newcomersByDay.merge(s.day(), 1L, Long::sum);
        }

        // 활성 지표
        long dau = activeOn(activeByDay, today, today);
        long wau = activeOn(activeByDay, today.minusDays(6), today);
        long mau = activeOn(activeByDay, today.minusDays(SERIES_DAYS - 1L), today);
        List<DayPoint> daily = new ArrayList<>();
        long dauSum = 0;
        for (LocalDate d = today.minusDays(SERIES_DAYS - 1L); !d.isAfter(today); d = d.plusDays(1)) {
            Set<Long> active = activeByDay.getOrDefault(d, Set.of());
            dauSum += active.size();
            daily.add(new DayPoint(d, active.size(), newcomersByDay.getOrDefault(d, 0L)));
        }
        double stickiness = mau == 0 ? 0 : round((double) dauSum / SERIES_DAYS / mau);

        // 퍼널
        LocalDate funnelFrom = today.minusDays(FUNNEL_FROM_DAYS_AGO);
        LocalDate funnelTo = today.minusDays(FUNNEL_TO_DAYS_AGO);
        long joined = 0;
        long focused = 0;
        long returned = 0;
        long retained = 0;
        for (Signup s : signups) {
            if (s.day().isBefore(funnelFrom) || s.day().isAfter(funnelTo)) {
                continue;
            }
            joined++;
            LocalDate focus = firstUse.getOrDefault(s.memberId(), Map.of()).get(ActivityFeature.FOCUS);
            if (focus != null && !focus.isBefore(s.day()) && ChronoUnit.DAYS.between(s.day(), focus) <= 6) {
                focused++;
            }
            Set<LocalDate> days = visits.getOrDefault(s.memberId(), Set.of());
            if (anyBetween(days, s.day().plusDays(1), s.day().plusDays(6))) {
                returned++;
            }
            if (anyBetween(days, s.day().plusDays(7), s.day().plusDays(13))) {
                retained++;
            }
        }
        Funnel funnel = new Funnel(funnelFrom, funnelTo, List.of(
                new FunnelStep("signup", "가입", joined, joined == 0 ? 0 : 1),
                new FunnelStep("first_focus", "7일 안에 첫 집중", focused, rate(focused, joined)),
                new FunnelStep("returned", "다른 날 다시 옴 (1~6일)", returned, rate(returned, joined)),
                new FunnelStep("week2", "2주차에도 옴 (7~13일)", retained, rate(retained, joined))));

        // 주별 재방문표
        LocalDate thisWeek = weekStart(today);
        Map<LocalDate, List<Long>> cohortMembers = new HashMap<>();
        for (Signup s : signups) {
            cohortMembers.computeIfAbsent(weekStart(s.day()), k -> new ArrayList<>()).add(s.memberId());
        }
        List<Cohort> cohorts = new ArrayList<>();
        for (int c = COHORT_WEEKS - 1; c >= 0; c--) {
            LocalDate start = thisWeek.minusWeeks(c);
            List<Long> members = cohortMembers.getOrDefault(start, List.of());
            List<Double> rates = new ArrayList<>();
            int partial = -1;
            for (int k = 0; k < COHORT_WEEKS; k++) {
                LocalDate from = start.plusWeeks(k);
                if (from.isAfter(today)) {
                    rates.add(null);
                    continue;
                }
                LocalDate to = from.plusDays(6);
                if (to.isAfter(today)) {
                    partial = k;
                }
                long back = members.stream().filter(m -> anyBetween(visits.getOrDefault(m, Set.of()), from, to)).count();
                rates.add(members.isEmpty() ? null : rate(back, members.size()));
            }
            cohorts.add(new Cohort(start, members.size(), rates, partial));
        }

        // 기능별 사용 (최근 7일, 그 전 7일)
        List<FeatureUse> features = new ArrayList<>();
        for (ActivityFeature f : ActivityFeature.values()) {
            if (f == ActivityFeature.VISIT) {
                continue;
            }
            long used = last7.getOrDefault(f, Set.of()).size();
            features.add(new FeatureUse(f, f.label(), used, rate(used, wau), prev7.getOrDefault(f, Set.of()).size()));
        }

        return new Report(today, new Overview(dau, wau, mau, stickiness), daily, funnel, cohorts, features);
    }

    static LocalDate weekStart(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private static long activeOn(Map<LocalDate, Set<Long>> activeByDay, LocalDate from, LocalDate to) {
        Set<Long> members = new HashSet<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            members.addAll(activeByDay.getOrDefault(d, Set.of()));
        }
        return members.size();
    }

    private static boolean anyBetween(Set<LocalDate> days, LocalDate from, LocalDate to) {
        for (LocalDate d : days) {
            if (!d.isBefore(from) && !d.isAfter(to)) {
                return true;
            }
        }
        return false;
    }

    private static double rate(long part, long whole) {
        return whole == 0 ? 0 : round((double) part / whole);
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
