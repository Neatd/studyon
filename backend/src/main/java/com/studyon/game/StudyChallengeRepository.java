package com.studyon.game;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface StudyChallengeRepository extends JpaRepository<StudyChallenge, Long> {

    /** 진행 중 + 끝난 지 얼마 안 된 챌린지 (최근 것부터) */
    List<StudyChallenge> findByStudyIdAndEndDateGreaterThanEqualOrderByEndDateAscIdDesc(Long studyId, LocalDate endedAfter);

    long countByStudyIdAndEndDateGreaterThanEqual(Long studyId, LocalDate today);

    @Modifying(flushAutomatically = true)
    @Query("delete from StudyChallenge c where c.studyId = :studyId")
    void deleteAllByStudyId(@Param("studyId") Long studyId);

    @Modifying(flushAutomatically = true)
    @Query("delete from StudyChallenge c where c.creatorId = :creatorId")
    void deleteAllByCreatorId(@Param("creatorId") Long creatorId);
}
