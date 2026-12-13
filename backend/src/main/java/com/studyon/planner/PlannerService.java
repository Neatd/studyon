package com.studyon.planner;

import com.studyon.ai.AiJson;
import com.studyon.ai.AiQuota;
import com.studyon.ai.GeminiClient;
import com.studyon.flashcard.domain.FlashcardRepository;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.member.domain.Member;
import com.studyon.member.domain.MemberRepository;
import com.studyon.planner.StudyPlanner.Block;
import com.studyon.planner.StudyPlanner.Day;
import com.studyon.planner.StudyPlanner.ExamIn;
import com.studyon.planner.StudyPlanner.Input;
import com.studyon.planner.StudyPlanner.Kind;
import com.studyon.planner.StudyPlanner.Plan;
import com.studyon.planner.StudyPlanner.SubjectIn;
import com.studyon.studylog.domain.StudyLogRepository;
import com.studyon.studylog.domain.SubjectFocusRow;
import com.studyon.subject.domain.Exam;
import com.studyon.subject.domain.ExamRepository;
import com.studyon.subject.domain.Subject;
import com.studyon.subject.domain.SubjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * AI 학습 플래너: 시험 D-day · 과목별 최근 공부 시간 · 하루 목표 · 복습 카드로 7일 계획을 짠다.
 * 계획의 뼈대(과목·시간 배분)는 늘 규칙(StudyPlanner)으로 정하고, AI 는 할 일 문구와 한 줄 요약만 다듬는다.
 * → AI 가 시간을 엉뚱하게 배분하거나 없는 과목을 만들 일이 없고, 키가 없어도 같은 계획이 나온다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class PlannerService {

    static final int RECENT_DAYS = 14;
    static final int MAX_TASK = 60;

    static final String SYSTEM = """
            너는 수험생의 학습 코치야. 이미 정해진 7일 학습 계획의 '할 일' 문구를 과목과 시험 단계에 맞게 구체적으로 다듬어.
            규칙:
            1. 과목·시간·순서는 바꾸지 마. 블록 수와 같은 개수의 할 일을 같은 순서로 써.
            2. 할 일은 40자 안의 한국어 한 줄. 예: "정규화 1~3NF 개념 정리 후 예제 5개".
            3. 과목 이름에서 짐작할 수 있는 실제 학습 내용을 써. 모르는 과목이면 일반적인 학습 방법으로.
            4. headline 은 이번 주 전략을 50자 안으로.
            JSON 으로만 답해: {"headline": "...", "tasks": ["...", "..."]}
            """;

    private final StudyPlanRepository planRepository;
    private final MemberRepository memberRepository;
    private final SubjectRepository subjectRepository;
    private final ExamRepository examRepository;
    private final StudyLogRepository studyLogRepository;
    private final FlashcardRepository flashcardRepository;
    private final AiQuota aiQuota;
    private final GeminiClient gemini;
    private final Clock clock;

    public record BlockView(Long subjectId, String subject, String color, int minutes, Kind kind, String task,
                            Integer doneMinutes) {
    }

    public record DayView(LocalDate date, boolean today, int plannedMinutes, List<BlockView> blocks) {
    }

    /** stale: 계획을 만든 지 7일이 지나 새로 만들 때가 됐다 */
    public record PlanView(LocalDate start, String headline, String generatedBy, LocalDateTime createdAt, boolean stale,
                           List<DayView> days) {
    }

    @Transactional(readOnly = true)
    public Optional<PlanView> current(Long memberId) {
        return planRepository.findByMemberId(memberId)
                .flatMap(p -> PlanCodec.read(p.getContent()).map(plan -> view(memberId, plan, p)));
    }

    public PlanView generate(Long memberId) {
        Member member = memberRepository.findById(memberId).orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        LocalDate today = LocalDate.now(clock);
        Map<Long, Long> recent = studyLogRepository.sumBySubject(memberId, today.minusDays(RECENT_DAYS - 1L).atStartOfDay()).stream()
                .filter(r -> r.getSubjectId() != null && r.getFocusSeconds() != null)
                .collect(Collectors.toMap(SubjectFocusRow::getSubjectId, SubjectFocusRow::getFocusSeconds));
        List<SubjectIn> subjects = subjectRepository.findByMemberIdOrderByCreatedAtAsc(memberId).stream()
                .map((Subject s) -> new SubjectIn(s.getId(), s.getName(), s.getColor(), recent.getOrDefault(s.getId(), 0L)))
                .toList();
        List<ExamIn> exams = examRepository.findByMemberIdAndExamDateGreaterThanEqualOrderByExamDateAsc(memberId, today).stream()
                .map((Exam e) -> new ExamIn(e.getTitle(), e.getExamDate(), e.getSubjectId()))
                .toList();
        long dueCards = flashcardRepository.countByMemberIdAndDueAtLessThanEqual(memberId, LocalDateTime.now(clock));

        Input input = new Input(today, member.getDailyGoalMinutes(), subjects, exams, dueCards);
        Plan plan = StudyPlanner.plan(input);
        String generatedBy = "RULE";
        if (!subjects.isEmpty() && aiQuota.tryAcquire(memberId, "PLAN")) {
            Optional<Plan> polished = polish(input, plan);
            if (polished.isPresent()) {
                plan = polished.get();
                generatedBy = "AI";
            }
        }

        String content = PlanCodec.write(plan);
        LocalDateTime now = LocalDateTime.now(clock);
        String by = generatedBy;
        StudyPlan saved = planRepository.findByMemberId(memberId)
                .map(p -> {
                    p.replace(content, by, now);
                    return p;
                })
                .orElseGet(() -> planRepository.save(new StudyPlan(memberId, content, by, now)));
        return view(memberId, plan, saved);
    }

    /** AI 는 할 일 문구만 바꾼다. 개수가 안 맞거나 형식이 틀리면 규칙 계획 그대로 */
    Optional<Plan> polish(Input input, Plan plan) {
        List<Block> study = plan.days().stream().flatMap(d -> d.blocks().stream()).filter(b -> b.kind() == Kind.STUDY).toList();
        if (study.isEmpty()) {
            return Optional.empty();
        }
        DateTimeFormatter md = DateTimeFormatter.ofPattern("M/d");
        StringBuilder prompt = new StringBuilder("[시험]\n");
        input.exams().forEach(e -> prompt.append("- ").append(e.title()).append(" ").append(e.date().format(md)).append('\n'));
        if (input.exams().isEmpty()) {
            prompt.append("- 없음\n");
        }
        prompt.append("[블록] (번호. 날짜 과목 분 — 지금 할 일)\n");
        int n = 1;
        for (Day day : plan.days()) {
            for (Block b : day.blocks()) {
                if (b.kind() == Kind.STUDY) {
                    prompt.append(n++).append(". ").append(day.date().format(md)).append(' ').append(b.subject()).append(' ')
                            .append(b.minutes()).append("분 — ").append(b.task()).append('\n');
                }
            }
        }
        return gemini.generateJson("planner", SYSTEM, prompt.toString(), 0.4, 2048)
                .flatMap(AiJson::parseObject)
                .flatMap(root -> {
                    List<String> tasks = AiJson.strings(root, "tasks", study.size() + 1, MAX_TASK);
                    if (tasks.size() != study.size()) {
                        return Optional.empty();
                    }
                    String headline = Optional.ofNullable(AiJson.string(root, "headline", 120)).orElse(plan.headline());
                    int[] i = {0};
                    List<Day> days = plan.days().stream()
                            .map(d -> new Day(d.date(), d.blocks().stream()
                                    .map(b -> b.kind() == Kind.STUDY ? b.withTask(tasks.get(i[0]++)) : b)
                                    .toList()))
                            .toList();
                    return Optional.of(new Plan(plan.start(), headline, days));
                });
    }

    private PlanView view(Long memberId, Plan plan, StudyPlan saved) {
        LocalDate today = LocalDate.now(clock);
        // 오늘 블록에는 오늘 과목별로 실제 공부한 시간을 붙인다
        Map<Long, Long> todaySeconds = plan.days().stream().anyMatch(d -> d.date().equals(today))
                ? studyLogRepository.sumBySubject(memberId, today.atStartOfDay()).stream()
                        .filter(r -> r.getSubjectId() != null && r.getFocusSeconds() != null)
                        .collect(Collectors.toMap(SubjectFocusRow::getSubjectId, SubjectFocusRow::getFocusSeconds))
                : Map.of();
        List<DayView> days = new ArrayList<>();
        for (Day day : plan.days()) {
            boolean isToday = day.date().equals(today);
            List<BlockView> blocks = day.blocks().stream().map(b -> new BlockView(b.subjectId(), b.subject(), b.color(), b.minutes(),
                    b.kind(), b.task(),
                    isToday && b.kind() == Kind.STUDY && b.subjectId() != null
                            ? (int) (todaySeconds.getOrDefault(b.subjectId(), 0L) / 60) : null)).toList();
            days.add(new DayView(day.date(), isToday, day.studyMinutes(), blocks));
        }
        boolean stale = !plan.start().plusDays(StudyPlanner.DAYS).isAfter(today);
        return new PlanView(plan.start(), plan.headline(), saved.getGeneratedBy(), saved.getCreatedAt(), stale, days);
    }
}
