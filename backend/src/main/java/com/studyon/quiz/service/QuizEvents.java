package com.studyon.quiz.service;

import java.util.List;

public final class QuizEvents {

    private QuizEvents() {
    }

    /** 채점이 끝났다. 틀린 문제는 오답노트(플래시카드)로 옮겨진다 */
    public record QuizGraded(Long memberId, Long notebookId, Long quizId, List<WrongAnswer> wrong) {
    }

    public record WrongAnswer(Long questionId, String question, List<String> choices, String correctAnswer, String explanation) {
    }
}
