package com.studyon.report.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface ReportRepository extends JpaRepository<Report, Long> {

    boolean existsByReporterIdAndTargetTypeAndTargetId(Long reporterId, ReportTargetType targetType, Long targetId);

    long countByTargetTypeAndTargetIdAndStatus(ReportTargetType targetType, Long targetId, ReportStatus status);

    long countByStatus(ReportStatus status);

    Page<Report> findByStatusOrderByCreatedAtDesc(ReportStatus status, Pageable pageable);

    /** 같은 대상의 열린 신고를 한 번에 처리 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Report r set r.status = :result, r.resolvedAt = :at
            where r.targetType = :type and r.targetId = :targetId and r.status = com.studyon.report.domain.ReportStatus.OPEN
            """)
    int resolveAllOpen(@Param("type") ReportTargetType type, @Param("targetId") Long targetId,
                       @Param("result") ReportStatus result, @Param("at") LocalDateTime at);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Report r where r.reporterId = :memberId")
    void deleteAllByReporterId(@Param("memberId") Long memberId);
}
