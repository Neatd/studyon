package com.studyon.study.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StudyMemberRepository extends JpaRepository<StudyMember, Long> {

    boolean existsByStudyIdAndMemberId(Long studyId, Long memberId);

    Optional<StudyMember> findByStudyIdAndMemberId(Long studyId, Long memberId);

    @EntityGraph(attributePaths = "member")
    List<StudyMember> findByStudyIdOrderByJoinedAtAsc(Long studyId);

    /** 내 스터디 목록: 스터디와 스터디장을 함께 로딩 */
    @EntityGraph(attributePaths = {"study", "study.leader"})
    Page<StudyMember> findByMemberId(Long memberId, Pageable pageable);

    @Modifying(clearAutomatically = true)
    @Query("delete from StudyMember sm where sm.study.id = :studyId")
    void deleteAllByStudyId(@Param("studyId") Long studyId);

    @Modifying(clearAutomatically = true)
    @Query("delete from StudyMember sm where sm.member.id = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
