package com.studyon.flashcard.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface FlashcardReviewRepository extends JpaRepository<FlashcardReview, Long> {

    java.util.List<FlashcardReview> findByCardIdIn(java.util.Collection<Long> cardIds);

    long countByMemberIdAndReviewedAtGreaterThanEqual(Long memberId, LocalDateTime from);

    long countByMemberIdAndReviewedAtGreaterThanEqualAndGradeNot(Long memberId, LocalDateTime from, ReviewGrade grade);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from FlashcardReview r where r.memberId = :memberId")
    void deleteByMemberId(@Param("memberId") Long memberId);
}
