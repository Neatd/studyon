package com.studyon.quiz.service;

import com.studyon.quiz.domain.Difficulty;
import com.studyon.quiz.domain.QuestionType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class QuizDtos {

    private QuizDtos() {
    }

    public record QuizRequest(
            @NotNull @Min(3) @Max(20) Integer count,
            @NotNull Difficulty difficulty,
            @NotNull @Size(min = 1) Set<QuestionType> types,
            @Size(max = 100) String focus,
            List<Long> sourceIds
    ) {
    }

    public record QuizSummary(Long id, Long notebookId, String title, Difficulty difficulty, int questionCount,
                              String generatedBy, Integer bestScore, Integer lastScore, int attempts, LocalDateTime createdAt) {
    }

    /** 풀이 화면용: 정답·해설 없음 */
    public record QuestionView(Long id, int seq, QuestionType type, String question, List<String> choices) {
    }

    /** mine: 내가 만든 문제집인지 (아니면 스터디에서 공유받은 것 → 노트북 링크·삭제 숨김) */
    public record QuizView(Long id, Long notebookId, String title, Difficulty difficulty, String generatedBy,
                           List<QuestionView> questions, LocalDateTime createdAt, boolean mine) {
    }

    public record SubmitRequest(@NotNull Map<Long, String> answers) {
    }

    public record SourceRef(Long chunkId, String sourceTitle, String page, String excerpt) {
    }

    public record QuestionResult(Long questionId, int seq, QuestionType type, String question, List<String> choices,
                                 String yourAnswer, String correctAnswer, boolean correct, String explanation, SourceRef source) {
    }

    public record AttemptResult(Long attemptId, Long quizId, String title, int score, int total, int percent,
                                int newFlashcards, List<QuestionResult> results, LocalDateTime createdAt) {
    }
}
