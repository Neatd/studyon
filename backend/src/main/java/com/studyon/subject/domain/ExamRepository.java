package com.studyon.subject.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExamRepository extends JpaRepository<Exam, Long> {

    List<Exam> findByMemberIdAndExamDateGreaterThanEqualOrderByExamDateAsc(Long memberId, LocalDate from);

    Optional<Exam> findByIdAndMemberId(Long id, Long memberId);

    long countByMemberIdAndExamDateGreaterThanEqual(Long memberId, LocalDate from);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Exam e set e.subjectId = null where e.subjectId = :subjectId")
    void detachSubject(@Param("subjectId") Long subjectId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Exam e where e.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
