package com.studyon.planner;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StudyPlanRepository extends JpaRepository<StudyPlan, Long> {

    Optional<StudyPlan> findByMemberId(Long memberId);

    @Modifying(flushAutomatically = true)
    @Query("delete from StudyPlan p where p.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
