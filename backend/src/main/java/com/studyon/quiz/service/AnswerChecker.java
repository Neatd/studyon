package com.studyon.quiz.service;

import com.studyon.quiz.domain.QuestionType;

/**
 * 채점. 객관식·OX 는 정확히 일치, 단답형은 띄어쓰기·대소문자·문장부호를 무시하고
 * 정답에 적힌 여러 표현(|로 구분) 중 하나와 같으면 정답.
 */
public final class AnswerChecker {

    private AnswerChecker() {
    }

    public static boolean isCorrect(QuestionType type, String expected, String submitted) {
        if (submitted == null || submitted.isBlank()) {
            return false;
        }
        return switch (type) {
            case MULTIPLE_CHOICE -> QuizParser.normalize(expected).equals(QuizParser.normalize(submitted));
            case TRUE_FALSE -> {
                String ox = QuizParser.toOx(submitted);
                yield ox != null && ox.equals(expected);
            }
            case SHORT_ANSWER -> {
                String given = QuizParser.normalize(submitted);
                for (String alt : expected.split("\\|")) {
                    if (!alt.isBlank() && QuizParser.normalize(alt).equals(given)) {
                        yield true;
                    }
                }
                yield false;
            }
        };
    }
}
