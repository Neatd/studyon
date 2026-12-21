package com.studyon.quiz.domain;

import com.studyon.game.MemberCount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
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

    /** 게임(XP): 기간 [from, to) 회원별 문제집 풀이 수와 맞힌 문제 수 */
    @Query("""
            select a.memberId as memberId, count(a) as total, sum(a.score) as amount
            from QuizAttempt a
            where a.createdAt >= :from and a.createdAt < :to
            group by a.memberId
            """)
    List<MemberCount> countByMember(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("""
            select a.memberId as memberId, count(a) as total, sum(a.score) as amount
            from QuizAttempt a
            where a.createdAt >= :from and a.createdAt < :to and a.memberId in :memberIds
            group by a.memberId
            """)
    List<MemberCount> countByMember(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                    @Param("memberIds") Collection<Long> memberIds);

    /** 학습 분석: 기간 이후 내 풀이 */
    List<QuizAttempt> findByMemberIdAndCreatedAtGreaterThanEqual(Long memberId, LocalDateTime from);
}
