package com.studyon.analytics;

import com.studyon.studylog.domain.PostureIssue;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 학습 분석 (순수 함수: 기록 목록 → 패턴·주간 리포트·인사이트).
 *
 * - 시간대 분석은 세션을 "시작 시각" 하나에 몰지 않고, 세션이 걸친 각 시간(정시~정시)에
 *   겹친 길이만큼 나눠 담는다. 23:30~01:10 세션은 23시·0시·1시에 나뉜다.
 * - 집중률 = 집중 시간 / 앉아 있던 시간(세션 길이). 자리 비움·딴짓으로 타이머가 멈춘 만큼 낮아진다.
 * - 자세 점수는 집중 시간 가중평균.
 */
public final class LearningAnalytics {

    /** 패턴(시간대·요일·세션 길이·과목)은 최근 28일 */
    public static final int PATTERN_DAYS = 28;
    /** 추이는 이번 주 포함 5주 */
    public static final int TREND_WEEKS = 5;
    static final long STUDY_DAY_SECONDS = 10 * 60;
    /** 시간대 비교에 넣으려면 그 시간에 최소 이만큼은 앉아 있었어야 한다 (우연 배제) */
    static final long MIN_HOUR_SAMPLE_SECONDS = 60 * 60;
    static final String[] WEEKDAYS = {"월", "화", "수", "목", "금", "토", "일"};

    private LearningAnalytics() {
    }

    // ── 입력 ──
    public record Session(LocalDateTime startedAt, LocalDateTime endedAt, int focusSeconds, Integer postureScore,
                          int postureWarnings, Long subjectId, Map<PostureIssue, Integer> issues) {
    }

    public record Attempt(LocalDateTime at, int score, int total) {
    }

    public record Review(LocalDateTime at, boolean remembered) {
    }

    public record SubjectInfo(Long id, String name, String color) {
    }

    // ── 출력 ──
    public record HourStat(int hour, long focusMinutes, Integer focusRate, Integer postureScore) {
    }

    public record DayStat(int weekday, String label, long focusMinutes, int studyDays, int days) {
    }

    /** heatmap[요일 0=월][시] = 집중 분 */
    public record Heatmap(long[][] minutes, long max) {
    }

    public record LengthStat(String label, int sessions, Integer focusRate, Integer postureScore) {
    }

    public record SubjectStat(Long subjectId, String name, String color, long minutes, long previousMinutes, int sharePercent) {
    }

    public record IssueStat(String code, String label, long count) {
    }

    public record WeekStat(LocalDate start, long focusMinutes, int studyDays, Integer postureScore, Integer quizPercent,
                           int quizzes, Integer recallPercent, int reviews, boolean current) {
    }

    public record WeeklyReport(LocalDate start, LocalDate end, long focusMinutes, long previousFocusMinutes, Integer changePercent,
                               int studyDays, int goalDays, int sessions, int averageSessionMinutes, List<Long> dailyMinutes,
                               String bestDay, Integer postureScore, Integer previousPostureScore, Integer quizPercent,
                               int reviews, String topSubject) {
    }

    public record Insight(String tone, String emoji, String title, String detail) {
    }

    public record Report(LocalDate from, LocalDate to, long totalMinutes, int sessions, List<HourStat> hours,
                         List<DayStat> weekdays, Heatmap heatmap, List<LengthStat> lengths, List<SubjectStat> subjects,
                         List<IssueStat> issues, List<WeekStat> weeks, WeeklyReport weekly, List<Insight> insights) {

        public boolean hasData() {
            return sessions > 0;
        }
    }

    /**
     * @param sessions  최근 56일(패턴 28일 + 비교용 이전 28일, 추이 5주를 덮음) 세션
     * @param attempts  추이 기간의 문제집 풀이
     * @param reviews   추이 기간의 카드 복습
     */
    public static Report analyze(List<Session> sessions, List<Attempt> attempts, List<Review> reviews,
                                 Map<Long, SubjectInfo> subjects, LocalDate today, int dailyGoalMinutes) {
        LocalDate from = today.minusDays(PATTERN_DAYS - 1L);
        LocalDate previousFrom = from.minusDays(PATTERN_DAYS);
        List<Session> recent = sessions.stream().filter(s -> !s.startedAt().toLocalDate().isBefore(from)).toList();

        // 시간대·요일 (겹친 만큼 나눠 담기)
        double[] hourFocus = new double[24];
        double[] hourElapsed = new double[24];
        double[] hourPostureWeighted = new double[24];
        double[] hourPostureWeight = new double[24];
        double[][] heat = new double[7][24];
        Map<LocalDate, Long> secondsByDay = new HashMap<>();
        for (Session s : recent) {
            secondsByDay.merge(s.startedAt().toLocalDate(), (long) s.focusSeconds(), Long::sum);
            long elapsed = Math.max(1, Duration.between(s.startedAt(), s.endedAt()).getSeconds());
            double ratio = Math.min(1.0, (double) s.focusSeconds() / elapsed);
            LocalDateTime cursor = s.startedAt();
            while (cursor.isBefore(s.endedAt())) {
                LocalDateTime slotEnd = cursor.truncatedTo(ChronoUnit.HOURS).plusHours(1);
                LocalDateTime end = slotEnd.isBefore(s.endedAt()) ? slotEnd : s.endedAt();
                double overlap = Duration.between(cursor, end).getSeconds();
                int h = cursor.getHour();
                double focus = overlap * ratio;
                hourFocus[h] += focus;
                hourElapsed[h] += overlap;
                if (s.postureScore() != null) {
                    hourPostureWeighted[h] += s.postureScore() * focus;
                    hourPostureWeight[h] += focus;
                }
                heat[cursor.getDayOfWeek().getValue() - 1][h] += focus;
                cursor = end;
            }
        }
        List<HourStat> hours = new ArrayList<>();
        for (int h = 0; h < 24; h++) {
            boolean enough = hourElapsed[h] >= MIN_HOUR_SAMPLE_SECONDS;
            hours.add(new HourStat(h, Math.round(hourFocus[h] / 60),
                    enough ? (int) Math.round(hourFocus[h] * 100 / hourElapsed[h]) : null,
                    enough && hourPostureWeight[h] > 0 ? (int) Math.round(hourPostureWeighted[h] / hourPostureWeight[h]) : null));
        }
        long[][] heatMinutes = new long[7][24];
        long heatMax = 0;
        for (int d = 0; d < 7; d++) {
            for (int h = 0; h < 24; h++) {
                heatMinutes[d][h] = Math.round(heat[d][h] / 60);
                heatMax = Math.max(heatMax, heatMinutes[d][h]);
            }
        }
        List<DayStat> weekdays = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            long minutes = 0;
            for (int h = 0; h < 24; h++) {
                minutes += heatMinutes[d][h];
            }
            int studyDays = 0;
            int days = 0;
            for (LocalDate day = from; !day.isAfter(today); day = day.plusDays(1)) {
                if (day.getDayOfWeek().getValue() - 1 == d) {
                    days++;
                    if (secondsByDay.getOrDefault(day, 0L) >= STUDY_DAY_SECONDS) {
                        studyDays++;
                    }
                }
            }
            weekdays.add(new DayStat(d, WEEKDAYS[d], minutes, studyDays, days));
        }

        // 세션 길이별
        int[][] bounds = {{0, 15}, {15, 30}, {30, 60}, {60, 90}, {90, Integer.MAX_VALUE}};
        String[] labels = {"15분 미만", "15~30분", "30~60분", "60~90분", "90분 이상"};
        List<LengthStat> lengths = new ArrayList<>();
        for (int i = 0; i < bounds.length; i++) {
            int lo = bounds[i][0];
            int hi = bounds[i][1];
            List<Session> bucket = recent.stream().filter(s -> {
                long m = Duration.between(s.startedAt(), s.endedAt()).toMinutes();
                return m >= lo && m < hi;
            }).toList();
            lengths.add(new LengthStat(labels[i], bucket.size(), focusRate(bucket), posture(bucket)));
        }

        // 과목 (최근 28일 vs 이전 28일)
        Map<Long, long[]> bySubject = new HashMap<>(); // [최근, 이전] 초
        for (Session s : sessions) {
            LocalDate day = s.startedAt().toLocalDate();
            if (day.isBefore(previousFrom)) {
                continue;
            }
            Long key = s.subjectId() != null && subjects.containsKey(s.subjectId()) ? s.subjectId() : 0L;
            bySubject.computeIfAbsent(key, k -> new long[2])[day.isBefore(from) ? 1 : 0] += s.focusSeconds();
        }
        long recentTotal = recent.stream().mapToLong(Session::focusSeconds).sum();
        List<SubjectStat> subjectStats = bySubject.entrySet().stream()
                .map(e -> {
                    SubjectInfo info = subjects.get(e.getKey());
                    return new SubjectStat(e.getKey() == 0L ? null : e.getKey(), info == null ? "과목 없음" : info.name(),
                            info == null ? null : info.color(), e.getValue()[0] / 60, e.getValue()[1] / 60,
                            recentTotal == 0 ? 0 : (int) Math.round(e.getValue()[0] * 100.0 / recentTotal));
                })
                .filter(s -> s.minutes() > 0 || s.previousMinutes() > 0)
                .sorted(Comparator.comparingLong(SubjectStat::minutes).reversed().thenComparing(SubjectStat::name))
                .toList();

        // 자세 문제 (최근 28일)
        Map<PostureIssue, Long> issueCounts = new EnumMap<>(PostureIssue.class);
        recent.forEach(s -> s.issues().forEach((k, v) -> issueCounts.merge(k, v.longValue(), Long::sum)));
        List<IssueStat> issues = issueCounts.entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<PostureIssue, Long>comparingByValue().reversed())
                .limit(3)
                .map(e -> new IssueStat(e.getKey().name(), e.getKey().label(), e.getValue()))
                .toList();

        // 주별 추이 (월요일 시작, 이번 주 포함)
        LocalDate thisMonday = today.with(DayOfWeek.MONDAY);
        List<WeekStat> weeks = new ArrayList<>();
        for (int i = TREND_WEEKS - 1; i >= 0; i--) {
            LocalDate start = thisMonday.minusWeeks(i);
            LocalDate end = start.plusDays(7);
            List<Session> ws = between(sessions, start, end);
            List<Attempt> wa = attempts.stream().filter(a -> in(a.at(), start, end)).toList();
            List<Review> wr = reviews.stream().filter(r -> in(r.at(), start, end)).toList();
            int score = wa.stream().mapToInt(Attempt::score).sum();
            int total = wa.stream().mapToInt(Attempt::total).sum();
            long remembered = wr.stream().filter(Review::remembered).count();
            weeks.add(new WeekStat(start, ws.stream().mapToLong(Session::focusSeconds).sum() / 60, studyDays(ws), posture(ws),
                    total == 0 ? null : (int) Math.round(score * 100.0 / total), wa.size(),
                    wr.isEmpty() ? null : (int) Math.round(remembered * 100.0 / wr.size()), wr.size(), i == 0));
        }

        WeeklyReport weekly = weekly(sessions, attempts, reviews, subjects, thisMonday.minusWeeks(1), dailyGoalMinutes);
        Report base = new Report(from, today, recentTotal / 60, recent.size(), hours, weekdays, new Heatmap(heatMinutes, heatMax),
                lengths, subjectStats, issues, weeks, weekly, List.of());
        return new Report(base.from(), base.to(), base.totalMinutes(), base.sessions(), hours, weekdays, base.heatmap(), lengths,
                subjectStats, issues, weeks, weekly, insights(base, recent));
    }

    /** 지난주(월~일) 리포트, 그 전주와 비교 */
    public static WeeklyReport weekly(List<Session> sessions, List<Attempt> attempts, List<Review> reviews,
                                      Map<Long, SubjectInfo> subjects, LocalDate start, int dailyGoalMinutes) {
        LocalDate end = start.plusDays(7);
        List<Session> ws = between(sessions, start, end);
        List<Session> prev = between(sessions, start.minusWeeks(1), start);
        long minutes = ws.stream().mapToLong(Session::focusSeconds).sum() / 60;
        long prevMinutes = prev.stream().mapToLong(Session::focusSeconds).sum() / 60;
        List<Long> daily = new ArrayList<>();
        int goalDays = 0;
        int bestIndex = -1;
        long best = 0;
        for (int i = 0; i < 7; i++) {
            LocalDate day = start.plusDays(i);
            long sec = ws.stream().filter(s -> s.startedAt().toLocalDate().equals(day)).mapToLong(Session::focusSeconds).sum();
            daily.add(sec / 60);
            if (sec >= dailyGoalMinutes * 60L) {
                goalDays++;
            }
            if (sec > best) {
                best = sec;
                bestIndex = i;
            }
        }
        List<Attempt> wa = attempts.stream().filter(a -> in(a.at(), start, end)).toList();
        int total = wa.stream().mapToInt(Attempt::total).sum();
        Map<Long, Long> bySubject = new HashMap<>();
        ws.stream().filter(s -> s.subjectId() != null && subjects.containsKey(s.subjectId()))
                .forEach(s -> bySubject.merge(s.subjectId(), (long) s.focusSeconds(), Long::sum));
        String topSubject = bySubject.entrySet().stream().max(Map.Entry.comparingByValue())
                .map(e -> subjects.get(e.getKey()).name()).orElse(null);
        return new WeeklyReport(start, start.plusDays(6), minutes, prevMinutes,
                prevMinutes == 0 ? null : (int) Math.round((minutes - prevMinutes) * 100.0 / prevMinutes),
                studyDays(ws), goalDays, ws.size(), ws.isEmpty() ? 0 : (int) (minutes / ws.size()), daily,
                bestIndex < 0 ? null : WEEKDAYS[bestIndex], posture(ws), posture(prev),
                total == 0 ? null : (int) Math.round(wa.stream().mapToInt(Attempt::score).sum() * 100.0 / total),
                (int) reviews.stream().filter(r -> in(r.at(), start, end)).count(), topSubject);
    }

    // ── 인사이트: 규칙으로 "그래서 뭘 하면 되는지"까지 ──
    static List<Insight> insights(Report r, List<Session> recent) {
        List<Insight> out = new ArrayList<>();
        if (!r.hasData()) {
            return out;
        }
        List<HourStat> hours = r.hours();

        // 1) 가장 많이 공부하는 2시간
        int peak = 0;
        long peakMinutes = -1;
        for (int h = 0; h < 24; h++) {
            long m = hours.get(h).focusMinutes() + hours.get((h + 1) % 24).focusMinutes();
            if (m > peakMinutes) {
                peakMinutes = m;
                peak = h;
            }
        }
        int share = r.totalMinutes() == 0 ? 0 : (int) Math.min(100, Math.round(peakMinutes * 100.0 / r.totalMinutes()));
        out.add(new Insight("info", "⏰", "주로 " + range(peak) + "에 공부해요",
                "최근 4주 공부 시간의 " + share + "%가 이 두 시간에 몰려 있어요."));

        // 2) 집중률이 가장 높은 시간 (표본 있는 시간 중 평균보다 5%p 이상)
        List<HourStat> sampled = hours.stream().filter(h -> h.focusRate() != null).toList();
        if (sampled.size() >= 2) {
            HourStat bestRate = sampled.stream().max(Comparator.comparingInt(HourStat::focusRate)).orElseThrow();
            int avg = (int) Math.round(sampled.stream().mapToInt(HourStat::focusRate).average().orElse(0));
            if (bestRate.focusRate() - avg >= 5 && bestRate.hour() != peak && bestRate.hour() != (peak + 1) % 24) {
                out.add(new Insight("good", "🎯", bestRate.hour() + "시대 집중률이 " + bestRate.focusRate() + "%로 가장 높아요",
                        "평균 " + avg + "%보다 높아요. 어렵거나 새로운 내용을 이 시간에 배치해 보세요."));
            }
        }

        // 3) 긴 세션에서 자세·집중이 무너지는지
        List<Session> longs = recent.stream().filter(s -> minutes(s) >= 60).toList();
        List<Session> shorts = recent.stream().filter(s -> minutes(s) >= 15 && minutes(s) < 60).toList();
        Integer longPosture = posture(longs);
        Integer shortPosture = posture(shorts);
        Integer longRate = focusRate(longs);
        Integer shortRate = focusRate(shorts);
        if (longs.size() >= 2 && shorts.size() >= 2) {
            if (longPosture != null && shortPosture != null && shortPosture - longPosture >= 5) {
                out.add(new Insight("warn", "🪑", "60분이 넘으면 자세 점수가 " + (shortPosture - longPosture) + "점 떨어져요",
                        "짧은 세션 " + shortPosture + "점 → 긴 세션 " + longPosture + "점. 50분마다 일어나 스트레칭해 보세요."));
            } else if (longRate != null && shortRate != null && shortRate - longRate >= 8) {
                out.add(new Insight("warn", "🔋", "60분이 넘으면 집중률이 " + (shortRate - longRate) + "%p 떨어져요",
                        "짧게 끊어 쉬는 편이 더 효율적이에요. 25~50분 단위로 나눠 보세요."));
            } else if (longPosture != null && shortPosture != null) {
                out.add(new Insight("good", "💪", "길게 공부해도 자세와 집중이 유지돼요",
                        "60분 이상 세션도 자세 " + longPosture + "점이에요. 지금 리듬을 유지하세요."));
            }
        }

        // 4) 늦은 밤 비중
        long lateNight = 0;
        for (int h = 0; h < 5; h++) {
            lateNight += hours.get(h).focusMinutes();
        }
        if (r.totalMinutes() >= 120 && lateNight * 100 / r.totalMinutes() >= 30) {
            out.add(new Insight("warn", "🌙", "공부의 " + lateNight * 100 / r.totalMinutes() + "%가 자정 이후예요",
                    "수면이 부족하면 기억이 덜 남아요. 같은 양을 조금 일찍 시작해 보세요."));
        }

        // 5) 주말 vs 평일 (하루 평균)
        double weekday = r.weekdays().subList(0, 5).stream().mapToLong(DayStat::focusMinutes).sum()
                / (double) Math.max(1, r.weekdays().subList(0, 5).stream().mapToInt(DayStat::days).sum());
        double weekend = r.weekdays().subList(5, 7).stream().mapToLong(DayStat::focusMinutes).sum()
                / (double) Math.max(1, r.weekdays().subList(5, 7).stream().mapToInt(DayStat::days).sum());
        if (weekday >= 20 && weekend < weekday * 0.5) {
            out.add(new Insight("info", "📅", "주말에는 평일의 " + Math.round(weekend * 100 / weekday) + "%만 공부해요",
                    "주말에 짧게라도 복습 카드를 넘기면 한 주 내용이 오래 남아요."));
        } else if (weekend >= 20 && weekday < weekend * 0.5) {
            out.add(new Insight("info", "📅", "주말에 몰아서 공부하는 편이에요",
                    "평일에 20분씩만 나눠도 같은 시간 대비 기억에 더 잘 남아요."));
        }

        // 6) 줄어든 과목
        r.subjects().stream()
                .filter(s -> s.subjectId() != null && s.previousMinutes() >= 60 && s.minutes() * 2 <= s.previousMinutes())
                .max(Comparator.comparingLong(s -> s.previousMinutes() - s.minutes()))
                .ifPresent(s -> out.add(new Insight("warn", "📉", s.name() + " 공부가 지난 4주보다 " + Math.round(100 - s.minutes() * 100.0 / s.previousMinutes()) + "% 줄었어요",
                        "이전 4주 " + hm(s.previousMinutes()) + " → 최근 4주 " + hm(s.minutes()) + ". 플래너에서 이 과목 블록을 늘려 보세요.")));

        // 7) 지난주 변화
        WeeklyReport w = r.weekly();
        if (w.changePercent() != null && Math.abs(w.changePercent()) >= 15) {
            boolean up = w.changePercent() > 0;
            out.add(new Insight(up ? "good" : "warn", up ? "📈" : "📉",
                    "지난주는 그 전주보다 " + Math.abs(w.changePercent()) + "% " + (up ? "더" : "덜") + " 공부했어요",
                    up ? "좋은 흐름이에요. 이번 주도 이어가 봐요." : "바쁜 한 주였나요? 이번 주는 하루 목표를 조금 낮춰 꾸준함부터 챙겨 봐요."));
        }

        // 8) 자세 습관
        if (!r.issues().isEmpty()) {
            IssueStat top = r.issues().get(0);
            out.add(new Insight("info", "🧍", "가장 잦은 자세 문제: " + top.label() + " (" + top.count() + "회)",
                    "집중 모드의 자세 가이드에서 바른 자세를 다시 맞춰 보세요."));
        }
        return out.stream().limit(6).toList();
    }

    // ── 도우미 ──
    /** 95 → "1시간 35분", 40 → "40분" */
    public static String hm(long minutes) {
        long h = minutes / 60;
        long m = minutes % 60;
        if (h == 0) {
            return m + "분";
        }
        return m == 0 ? h + "시간" : h + "시간 " + m + "분";
    }

    static String range(int hour) {
        return hour + "~" + (hour + 2) % 24 + "시";
    }

    static long minutes(Session s) {
        return Duration.between(s.startedAt(), s.endedAt()).toMinutes();
    }

    static List<Session> between(List<Session> sessions, LocalDate start, LocalDate end) {
        return sessions.stream().filter(s -> in(s.startedAt(), start, end)).toList();
    }

    static boolean in(LocalDateTime t, LocalDate start, LocalDate end) {
        return !t.toLocalDate().isBefore(start) && t.toLocalDate().isBefore(end);
    }

    static int studyDays(List<Session> sessions) {
        Map<LocalDate, Long> byDay = new HashMap<>();
        sessions.forEach(s -> byDay.merge(s.startedAt().toLocalDate(), (long) s.focusSeconds(), Long::sum));
        return (int) byDay.values().stream().filter(v -> v >= STUDY_DAY_SECONDS).count();
    }

    static Integer focusRate(List<Session> sessions) {
        long elapsed = sessions.stream().mapToLong(s -> Math.max(1, Duration.between(s.startedAt(), s.endedAt()).getSeconds())).sum();
        long focus = sessions.stream().mapToLong(Session::focusSeconds).sum();
        return sessions.isEmpty() ? null : (int) Math.min(100, Math.round(focus * 100.0 / elapsed));
    }

    static Integer posture(List<Session> sessions) {
        long weighted = 0;
        long weight = 0;
        for (Session s : sessions) {
            if (s.postureScore() != null && s.focusSeconds() > 0) {
                weighted += (long) s.postureScore() * s.focusSeconds();
                weight += s.focusSeconds();
            }
        }
        return weight == 0 ? null : (int) Math.round((double) weighted / weight);
    }
}
