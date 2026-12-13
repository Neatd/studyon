package com.studyon.planner;

import com.studyon.planner.StudyPlanner.Block;
import com.studyon.planner.StudyPlanner.Day;
import com.studyon.planner.StudyPlanner.Kind;
import com.studyon.planner.StudyPlanner.Plan;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 계획 저장 형식: 첫 줄 "#시작일\t한 줄 요약", 이후 블록마다 "날짜\t과목id\t분\t종류\t색\t과목명\t할 일" */
public final class PlanCodec {

    private PlanCodec() {
    }

    public static String write(Plan plan) {
        StringBuilder sb = new StringBuilder("#").append(plan.start()).append('\t').append(clean(plan.headline())).append('\n');
        for (Day day : plan.days()) {
            if (day.blocks().isEmpty()) {
                sb.append(day.date()).append("\t-\t0\tSTUDY\t-\t-\t-\n"); // 빈 날도 자리를 남긴다
            }
            for (Block b : day.blocks()) {
                sb.append(day.date()).append('\t')
                        .append(b.subjectId() == null ? "-" : b.subjectId()).append('\t')
                        .append(b.minutes()).append('\t')
                        .append(b.kind()).append('\t')
                        .append(b.color() == null ? "-" : b.color()).append('\t')
                        .append(clean(b.subject())).append('\t')
                        .append(clean(b.task())).append('\n');
            }
        }
        return sb.toString();
    }

    public static Optional<Plan> read(String text) {
        if (text == null || !text.startsWith("#")) {
            return Optional.empty();
        }
        String[] lines = text.split("\n");
        String[] head = lines[0].substring(1).split("\t", 2);
        try {
            LocalDate start = LocalDate.parse(head[0]);
            Map<LocalDate, List<Block>> days = new LinkedHashMap<>();
            for (int i = 1; i < lines.length; i++) {
                String[] f = lines[i].split("\t", -1);
                if (f.length != 7) {
                    continue;
                }
                LocalDate date = LocalDate.parse(f[0]);
                List<Block> blocks = days.computeIfAbsent(date, k -> new ArrayList<>());
                if ("-".equals(f[5]) && "0".equals(f[2])) {
                    continue;
                }
                blocks.add(new Block("-".equals(f[1]) ? null : Long.valueOf(f[1]), f[5], "-".equals(f[4]) ? null : f[4],
                        Integer.parseInt(f[2]), Kind.valueOf(f[3]), f[6]));
            }
            List<Day> result = days.entrySet().stream().map(e -> new Day(e.getKey(), List.copyOf(e.getValue()))).toList();
            return Optional.of(new Plan(start, head.length > 1 ? head[1] : "", result));
        } catch (DateTimeParseException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').strip();
    }
}
