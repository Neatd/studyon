package com.studyon.coach.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface CoachReportRepository extends JpaRepository<CoachReport, Long> {

    Optional<CoachReport> findFirstByMemberIdOrderByCreatedAtDesc(Long memberId);

    long countByMemberIdAndCreatedAtGreaterThanEqual(Long memberId, LocalDateTime from);

    @Modifying(clearAutomatically = true)
    @Query("delete from CoachReport r where r.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
