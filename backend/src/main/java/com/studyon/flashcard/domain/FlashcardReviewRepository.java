package com.studyon.flashcard.domain;

import com.studyon.game.MemberCount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface FlashcardReviewRepository extends JpaRepository<FlashcardReview, Long> {

    List<FlashcardReview> findByCardIdIn(Collection<Long> cardIds);

    long countByMemberIdAndReviewedAtGreaterThanEqual(Long memberId, LocalDateTime from);

    long countByMemberIdAndReviewedAtGreaterThanEqualAndGradeNot(Long memberId, LocalDateTime from, ReviewGrade grade);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from FlashcardReview r where r.memberId = :memberId")
    void deleteByMemberId(@Param("memberId") Long memberId);

    /** 게임(XP): 기간 [from, to) 회원별 복습 카드 수 */
    @Query("""
            select r.memberId as memberId, count(r) as total, count(r) as amount
            from FlashcardReview r
            where r.reviewedAt >= :from and r.reviewedAt < :to
            group by r.memberId
            """)
    List<MemberCount> countByMember(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    long countByMemberId(Long memberId);

    @Query("""
            select r.memberId as memberId, count(r) as total, count(r) as amount
            from FlashcardReview r
            where r.reviewedAt >= :from and r.reviewedAt < :to and r.memberId in :memberIds
            group by r.memberId
            """)
    List<MemberCount> countByMember(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                    @Param("memberIds") Collection<Long> memberIds);

    /** 학습 분석: 기간 이후 내 복습 */
    List<FlashcardReview> findByMemberIdAndReviewedAtGreaterThanEqual(Long memberId, LocalDateTime from);
}
