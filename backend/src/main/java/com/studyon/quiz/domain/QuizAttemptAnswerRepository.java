package com.studyon.quiz.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface QuizAttemptAnswerRepository extends JpaRepository<QuizAttemptAnswer, Long> {

    List<QuizAttemptAnswer> findByAttemptId(Long attemptId);

    List<QuizAttemptAnswer> findByAttemptIdIn(Collection<Long> attemptIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from QuizAttemptAnswer a where a.attemptId in :attemptIds")
    void deleteByAttemptIds(@Param("attemptIds") Collection<Long> attemptIds);
}
