package com.studyon.quiz.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Arrays;
import java.util.List;

@Getter
@Entity
@Table(name = "quiz_questions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuizQuestion {

    /** 보기는 줄바꿈으로 이어 저장한다 (보기 안의 줄바꿈은 만들 때 공백으로 바꿈) */
    private static final String SEP = "\n";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "quiz_id", nullable = false)
    private Long quizId;

    @Column(nullable = false)
    private int seq;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionType type;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String question;

    @Column(columnDefinition = "TEXT")
    private String choices;

    @Column(nullable = false, length = 300)
    private String answer;

    @Column(columnDefinition = "TEXT")
    private String explanation;

    @Column(name = "chunk_id")
    private Long chunkId;

    public QuizQuestion(Long quizId, int seq, QuestionType type, String question, List<String> choices,
                        String answer, String explanation, Long chunkId) {
        this.quizId = quizId;
        this.seq = seq;
        this.type = type;
        this.question = question;
        this.choices = choices == null || choices.isEmpty() ? null
                : String.join(SEP, choices.stream().map(c -> c.replace('\n', ' ')).toList());
        this.answer = answer;
        this.explanation = explanation;
        this.chunkId = chunkId;
    }

    public List<String> choiceList() {
        return choices == null ? List.of() : Arrays.asList(choices.split(SEP));
    }

    /** 화면에 보여줄 대표 정답 (단답형의 다른 표현은 숨김) */
    public String displayAnswer() {
        return type == QuestionType.SHORT_ANSWER ? answer.split("\\|")[0].strip() : answer;
    }
}
