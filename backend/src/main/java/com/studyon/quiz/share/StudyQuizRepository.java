package com.studyon.quiz.share;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 일괄 삭제는 영속성 컨텍스트를 비우지 않는다(clearAutomatically 없음).
 * 스터디 탈퇴처럼 이미 불러온 스터디 엔티티를 바꾸는 도중에 호출되므로, 비우면 그 변경(멤버 수 감소)이 저장되지 않는다.
 */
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

    // 영속성 컨텍스트를 비우지 않는다: 스터디 탈퇴·삭제 중 이미 불러온(잠근) 스터디 엔티티의 변경이 사라지지 않게
    @Modifying(flushAutomatically = true)
    @Query("delete from StudyQuiz sq where sq.quizId in :quizIds")
    void deleteByQuizIds(@Param("quizIds") Collection<Long> quizIds);

    @Modifying(flushAutomatically = true)
    @Query("delete from StudyQuiz sq where sq.studyId = :studyId")
    void deleteAllByStudyId(@Param("studyId") Long studyId);

    /** 스터디를 나가면 내가 공유했던 문제집도 공유 해제 */
    @Modifying(flushAutomatically = true)
    @Query("delete from StudyQuiz sq where sq.studyId = :studyId and sq.sharedBy = :memberId")
    void deleteByStudyIdAndSharedBy(@Param("studyId") Long studyId, @Param("memberId") Long memberId);
}
