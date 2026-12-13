package com.studyon.quiz.share;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudyQuizRepository extends JpaRepository<StudyQuiz, Long> {

    List<StudyQuiz> findByStudyIdOrderBySharedAtDescIdDesc(Long studyId);

    List<StudyQuiz> findByQuizId(Long quizId);

    Optional<StudyQuiz> findByStudyIdAndQuizId(Long studyId, Long quizId);

    boolean existsByStudyIdAndQuizId(Long studyId, Long quizId);

    /** 이 회원이 멤버인 스터디 중 하나에라도 공유된 문제집인가 (공유받은 사람의 풀기 권한) */
    @Query("""
            select case when count(sq) > 0 then true else false end from StudyQuiz sq, StudyMember sm
            where sq.quizId = :quizId and sm.study.id = sq.studyId and sm.member.id = :memberId
            """)
    boolean isSharedTo(@Param("quizId") Long quizId, @Param("memberId") Long memberId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from StudyQuiz sq where sq.quizId in :quizIds")
    void deleteByQuizIds(@Param("quizIds") Collection<Long> quizIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from StudyQuiz sq where sq.studyId = :studyId")
    void deleteAllByStudyId(@Param("studyId") Long studyId);

    /** 스터디를 나가면 내가 공유했던 문제집도 공유 해제 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from StudyQuiz sq where sq.studyId = :studyId and sq.sharedBy = :memberId")
    void deleteByStudyIdAndSharedBy(@Param("studyId") Long studyId, @Param("memberId") Long memberId);
}
