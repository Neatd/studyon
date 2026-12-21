package com.studyon.quiz.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface QuizQuestionRepository extends JpaRepository<QuizQuestion, Long> {

    List<QuizQuestion> findByQuizIdOrderBySeqAsc(Long quizId);

    List<QuizQuestion> findByQuizIdIn(java.util.Collection<Long> quizIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from QuizQuestion q where q.quizId in :quizIds")
    void deleteByQuizIds(@Param("quizIds") Collection<Long> quizIds);
}
