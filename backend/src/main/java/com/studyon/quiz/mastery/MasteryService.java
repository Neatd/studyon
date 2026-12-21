package com.studyon.quiz.mastery;

import com.studyon.flashcard.domain.Flashcard;
import com.studyon.flashcard.domain.FlashcardRepository;
import com.studyon.flashcard.domain.FlashcardReview;
import com.studyon.flashcard.domain.FlashcardReviewRepository;
import com.studyon.flashcard.domain.ReviewGrade;
import com.studyon.notebook.service.NotebookAccess;
import com.studyon.quiz.domain.Quiz;
import com.studyon.quiz.domain.QuizAttempt;
import com.studyon.quiz.domain.QuizAttemptAnswer;
import com.studyon.quiz.domain.QuizAttemptAnswerRepository;
import com.studyon.quiz.domain.QuizAttemptRepository;
import com.studyon.quiz.domain.QuizQuestion;
import com.studyon.quiz.domain.QuizQuestionRepository;
import com.studyon.quiz.domain.QuizRepository;
import com.studyon.quiz.mastery.ConceptMastery.Level;
import com.studyon.quiz.mastery.ConceptMastery.Mastery;
import com.studyon.quiz.mastery.ConceptMastery.Observation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 노트북의 개념별 숙련도: 이 노트북 문제집의 내 풀이 + 그 문제에서 나온 오답 카드의 복습 결과.
 * 약한 개념 3개는 "약점 집중 문제집"의 주제로 쓴다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MasteryService {

    static final int WEAKEST = 3;

    private final NotebookAccess access;
    private final QuizRepository quizRepository;
    private final QuizQuestionRepository questionRepository;
    private final QuizAttemptRepository attemptRepository;
    private final QuizAttemptAnswerRepository answerRepository;
    private final FlashcardRepository flashcardRepository;
    private final FlashcardReviewRepository reviewRepository;
    private final Clock clock;

    public record ConceptView(String concept, int percent, Level level, int observations, int correct, LocalDateTime lastSeen) {
    }

    /** weakest: 약점 집중 문제집에 쓸 개념 (숙련이 아닌 것 중 가장 약한 3개) */
    public record MasteryView(List<ConceptView> concepts, List<String> weakest, int mastered, int learning, int weak) {
    }

    public MasteryView of(Long memberId, Long notebookId) {
        access.requireOwner(notebookId, memberId);
        List<Long> quizIds = quizRepository.findByNotebookIdOrderByIdDesc(notebookId).stream().map(Quiz::getId).toList();
        if (quizIds.isEmpty()) {
            return new MasteryView(List.of(), List.of(), 0, 0, 0);
        }
        Map<Long, String> conceptByQuestion = new HashMap<>();
        for (QuizQuestion q : questionRepository.findByQuizIdIn(quizIds)) {
            String c = q.conceptOrFallback();
            if (c != null) {
                conceptByQuestion.put(q.getId(), c);
            }
        }

        List<Observation> observations = new ArrayList<>();
        Map<Long, QuizAttempt> attempts = attemptRepository.findByQuizIdInAndMemberIdInOrderByIdAsc(quizIds, List.of(memberId)).stream()
                .collect(Collectors.toMap(QuizAttempt::getId, Function.identity()));
        if (!attempts.isEmpty()) {
            for (QuizAttemptAnswer a : answerRepository.findByAttemptIdIn(attempts.keySet())) {
                String concept = conceptByQuestion.get(a.getQuestionId());
                if (concept != null) {
                    observations.add(new Observation(concept, a.isCorrect(), attempts.get(a.getAttemptId()).getCreatedAt()));
                }
            }
        }
        // 오답 카드 복습: "다시"(AGAIN) 는 틀림, 나머지는 기억해 냄
        Map<Long, Long> questionByCard = flashcardRepository.findByMemberIdAndSourceQuestionIdIn(memberId, conceptByQuestion.keySet()).stream()
                .collect(Collectors.toMap(Flashcard::getId, Flashcard::getSourceQuestionId));
        if (!questionByCard.isEmpty()) {
            for (FlashcardReview r : reviewRepository.findByCardIdIn(questionByCard.keySet())) {
                String concept = conceptByQuestion.get(questionByCard.get(r.getCardId()));
                if (concept != null) {
                    observations.add(new Observation(concept, r.getGrade() != ReviewGrade.AGAIN, r.getReviewedAt()));
                }
            }
        }

        List<Mastery> mastery = ConceptMastery.compute(observations, LocalDateTime.now(clock));
        List<ConceptView> concepts = mastery.stream()
                .map(m -> new ConceptView(m.concept(), m.percent(), m.level(), m.observations(), m.correct(), m.lastSeen()))
                .toList();
        List<String> weakest = mastery.stream().filter(m -> m.level() != Level.MASTERED).limit(WEAKEST).map(Mastery::concept).toList();
        return new MasteryView(concepts, weakest,
                (int) mastery.stream().filter(m -> m.level() == Level.MASTERED).count(),
                (int) mastery.stream().filter(m -> m.level() == Level.LEARNING).count(),
                (int) mastery.stream().filter(m -> m.level() == Level.WEAK).count());
    }
}
