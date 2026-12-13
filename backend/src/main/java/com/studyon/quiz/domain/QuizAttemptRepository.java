package com.studyon.quiz.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    List<QuizAttempt> findByQuizIdOrderByIdDesc(Long quizId);

    List<QuizAttempt> findByQuizIdIn(Collection<Long> quizIds);

    List<QuizAttempt> findByQuizIdAndMemberIdInOrderByIdAsc(Long quizId, Collection<Long> memberIds);

    List<QuizAttempt> findByQuizIdInAndMemberIdInOrderByIdAsc(Collection<Long> quizIds, Collection<Long> memberIds);

    List<QuizAttempt> findByMemberId(Long memberId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from QuizAttempt a where a.memberId = :memberId")
    void deleteByMemberId(@Param("memberId") Long memberId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from QuizAttempt a where a.quizId in :quizIds")
    void deleteByQuizIds(@Param("quizIds") Collection<Long> quizIds);
}
