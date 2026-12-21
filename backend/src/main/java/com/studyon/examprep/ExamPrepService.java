package com.studyon.examprep;

import com.studyon.examprep.ExamPrepPlanner.ConceptIn;
import com.studyon.examprep.ExamPrepPlanner.Input;
import com.studyon.examprep.ExamPrepPlanner.MockIn;
import com.studyon.examprep.ExamPrepPlanner.Plan;
import com.studyon.flashcard.domain.FlashcardRepository;
import com.studyon.flashcard.domain.FlashcardReviewRepository;
import com.studyon.global.error.BusinessException;
import com.studyon.global.error.ErrorCode;
import com.studyon.notebook.domain.Notebook;
import com.studyon.notebook.domain.NotebookRepository;
import com.studyon.notebook.service.NotebookAccess;
import com.studyon.notebook.service.StudyGuideService;
import com.studyon.notebook.service.StudyGuideService.GuideResponse;
import com.studyon.quiz.domain.Difficulty;
import com.studyon.quiz.domain.QuestionType;
import com.studyon.quiz.domain.Quiz;
import com.studyon.quiz.domain.QuizAttempt;
import com.studyon.quiz.domain.QuizAttemptRepository;
import com.studyon.quiz.domain.QuizRepository;
import com.studyon.quiz.mastery.ConceptMastery;
import com.studyon.quiz.mastery.MasteryService;
import com.studyon.quiz.mastery.MasteryService.ConceptView;
import com.studyon.quiz.mastery.MasteryService.MasteryView;
import com.studyon.quiz.service.QuizDtos.QuizRequest;
import com.studyon.quiz.service.QuizDtos.QuizView;
import com.studyon.quiz.service.QuizService;
import com.studyon.subject.domain.Exam;
import com.studyon.subject.domain.ExamRepository;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 시험 대비 모드: 시험 ↔ AI 노트북(시험 범위)을 잇고, 노트북의 개념 숙련도로 시험 날까지의 계획과 모의고사를 만든다.
 * 계획은 저장하지 않고 열 때마다 계산한다 (ExamPrepPlanner).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExamPrepService {

    static final int MAX_UNTESTED = 12;

    private final ExamRepository examRepository;
    private final ExamMockRepository mockRepository;
    private final NotebookRepository notebookRepository;
    private final NotebookAccess notebookAccess;
    private final MasteryService masteryService;
    private final StudyGuideService guideService;
    private final QuizService quizService;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository attemptRepository;
    private final FlashcardRepository flashcardRepository;
    private final FlashcardReviewRepository reviewRepository;
    private final Clock clock;

    public record LinkRequest(@NotNull Long notebookId) {
    }

    public record ExamInfo(Long id, String title, LocalDate examDate, long dDay, Long notebookId, String notebookTitle) {
    }

    /** percent: 첫 풀이 점수 (아직 안 풀었으면 null) */
    public record MockView(int round, Long quizId, LocalDateTime createdAt, Integer percent) {
    }

    public record Counts(int mastered, int learning, int weak, int untested) {
    }

    /** notebook 이 없으면 concepts·plan 이 비어 있고 화면은 노트북 고르기를 보여 준다 */
    public record PrepView(ExamInfo exam, Integer readiness, Counts counts, List<ConceptView> concepts, List<String> untested,
                           List<MockView> mocks, Plan plan) {
    }

    public record MockStarted(Long quizId, int round) {
    }

    public PrepView prep(Long memberId, Long examId) {
        Exam exam = requireExam(memberId, examId);
        LocalDate today = LocalDate.now(clock);
        Notebook notebook = linkedNotebook(exam, memberId);
        ExamInfo info = new ExamInfo(exam.getId(), exam.getTitle(), exam.getExamDate(),
                ChronoUnit.DAYS.between(today, exam.getExamDate()), notebook == null ? null : notebook.getId(),
                notebook == null ? null : notebook.getTitle());
        if (notebook == null) {
            return new PrepView(info, null, new Counts(0, 0, 0, 0), List.of(), List.of(), List.of(), null);
        }

        MasteryView mastery = masteryService.of(memberId, notebook.getId());
        List<String> untested = untested(memberId, notebook.getId(), mastery.concepts());
        List<ExamMock> mocks = liveMocks(exam.getId());
        Map<Long, Integer> firstPercent = firstPercent(memberId, mocks);
        List<MockView> mockViews = mocks.stream()
                .map(m -> new MockView(m.getRound(), m.getQuizId(), m.getCreatedAt(), firstPercent.get(m.getQuizId())))
                .toList();

        LocalDateTime startOfDay = today.atStartOfDay();
        Set<Long> mockQuizIds = mocks.stream().map(ExamMock::getQuizId).collect(Collectors.toSet());
        Set<Long> notebookQuizIds = quizRepository.findByNotebookIdOrderByIdDesc(notebook.getId()).stream()
                .map(Quiz::getId).collect(Collectors.toSet());
        boolean drilledToday = attemptRepository.findByMemberIdAndCreatedAtGreaterThanEqual(memberId, startOfDay).stream()
                .anyMatch(a -> notebookQuizIds.contains(a.getQuizId()) && !mockQuizIds.contains(a.getQuizId()));
        long dueCards = flashcardRepository.findByMemberIdAndNotebookIdAndDueAtLessThanEqualOrderByDueAtAsc(
                memberId, notebook.getId(), LocalDateTime.now(clock)).size();
        long reviewedToday = reviewRepository.countByMemberIdAndReviewedAtGreaterThanEqual(memberId, startOfDay);

        List<ConceptIn> concepts = mastery.concepts().stream()
                .map(c -> new ConceptIn(c.concept(), c.percent(), c.level(), c.lastSeen() == null ? null : c.lastSeen().toLocalDate()))
                .toList();
        // 모의고사 "날짜"는 첫 풀이가 아니라 만든 날 기준 (만들어 두고 안 풀었어도 그날 몫으로 본다)
        List<MockIn> mockIns = mocks.stream()
                .map(m -> new MockIn(m.getRound(), m.getCreatedAt().toLocalDate(), firstPercent.containsKey(m.getQuizId())))
                .toList();
        Plan plan = ExamPrepPlanner.plan(new Input(today, exam.getExamDate(), concepts, untested, dueCards, reviewedToday,
                drilledToday, mockIns));
        return new PrepView(info, plan.readiness(),
                new Counts(mastery.mastered(), mastery.learning(), mastery.weak(), untested.size()),
                mastery.concepts(), untested, mockViews, plan);
    }

    @Transactional
    public PrepView link(Long memberId, Long examId, Long notebookId) {
        Exam exam = requireExam(memberId, examId);
        notebookAccess.requireOwner(notebookId, memberId);
        exam.linkNotebook(notebookId);
        return prep(memberId, examId);
    }

    /**
     * 모의고사: 노트북 전체에서 15문제, 약한 개념 3개에 집중. 오늘 만들어 두고 아직 안 푼 모의고사가 있으면 그것을 돌려준다
     * (두 번 눌러 AI 사용량이 두 번 빠지지 않게).
     */
    @Transactional
    public MockStarted startMock(Long memberId, Long examId) {
        Exam exam = requireExam(memberId, examId);
        if (exam.getExamDate().isBefore(LocalDate.now(clock))) {
            throw new BusinessException(ErrorCode.EXAM_OVER);
        }
        Notebook notebook = linkedNotebook(exam, memberId);
        if (notebook == null) {
            throw new BusinessException(ErrorCode.EXAM_NO_NOTEBOOK);
        }
        List<ExamMock> mocks = liveMocks(exam.getId());
        LocalDate today = LocalDate.now(clock);
        Map<Long, Integer> firstPercent = firstPercent(memberId, mocks);
        for (ExamMock m : mocks) {
            if (m.getCreatedAt().toLocalDate().equals(today) && !firstPercent.containsKey(m.getQuizId())) {
                return new MockStarted(m.getQuizId(), m.getRound());
            }
        }
        int round = mocks.stream().mapToInt(ExamMock::getRound).max().orElse(0) + 1;
        List<String> weakest = masteryService.of(memberId, notebook.getId()).weakest();
        String focus = weakest.isEmpty() ? null : truncate("약한 개념 위주: " + String.join(", ", weakest), 100);
        QuizRequest request = new QuizRequest(ExamPrepPlanner.MOCK_QUESTIONS, Difficulty.NORMAL,
                EnumSet.allOf(QuestionType.class), focus, null);
        QuizView quiz = quizService.generate(memberId, notebook.getId(), request,
                truncate(exam.getTitle(), 80) + " 모의고사 " + round + "회");
        mockRepository.save(new ExamMock(exam.getId(), quiz.id(), round, LocalDateTime.now(clock)));
        return new MockStarted(quiz.id(), round);
    }

    private Exam requireExam(Long memberId, Long examId) {
        return examRepository.findByIdAndMemberId(examId, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EXAM_NOT_FOUND));
    }

    /** 노트북을 지웠거나 남의 것이면 연결이 없는 것으로 본다 */
    private Notebook linkedNotebook(Exam exam, Long memberId) {
        if (exam.getNotebookId() == null) {
            return null;
        }
        return notebookRepository.findById(exam.getNotebookId())
                .filter(n -> n.getMemberId().equals(memberId))
                .orElse(null);
    }

    /** 문제집이 지워진 회차는 빼고 */
    private List<ExamMock> liveMocks(Long examId) {
        List<ExamMock> mocks = mockRepository.findByExamIdOrderByRoundAsc(examId);
        if (mocks.isEmpty()) {
            return mocks;
        }
        Set<Long> alive = new HashSet<>();
        quizRepository.findAllById(mocks.stream().map(ExamMock::getQuizId).toList()).forEach(q -> alive.add(q.getId()));
        return mocks.stream().filter(m -> alive.contains(m.getQuizId())).toList();
    }

    private Map<Long, Integer> firstPercent(Long memberId, List<ExamMock> mocks) {
        Map<Long, Integer> result = new LinkedHashMap<>();
        if (mocks.isEmpty()) {
            return result;
        }
        for (QuizAttempt a : attemptRepository.findByQuizIdInAndMemberIdInOrderByIdAsc(
                mocks.stream().map(ExamMock::getQuizId).toList(), List.of(memberId))) {
            result.putIfAbsent(a.getQuizId(), a.getTotal() == 0 ? 0 : Math.round(a.getScore() * 100f / a.getTotal()));
        }
        return result;
    }

    /** 학습 가이드의 용어 중 아직 문제로 확인하지 않은 것 */
    private List<String> untested(Long memberId, Long notebookId, List<ConceptView> concepts) {
        Set<String> seen = concepts.stream().map(c -> ConceptMastery.key(c.concept())).collect(Collectors.toSet());
        return guideService.latest(memberId, notebookId).map(GuideResponse::terms).orElse(List.of()).stream()
                .map(StudyGuideService.Term::term)
                .filter(t -> t != null && !t.isBlank() && seen.add(ConceptMastery.key(t)))
                .limit(MAX_UNTESTED)
                .toList();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
