package com.studyon.ai;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface AiUsageRepository extends JpaRepository<AiUsage, Long> {

    long countByMemberIdAndCreatedAtGreaterThanEqual(Long memberId, LocalDateTime from);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from AiUsage u where u.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
