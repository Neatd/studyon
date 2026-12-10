package com.studyon.study.domain;

import com.studyon.member.domain.Category;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StudyRepository extends JpaRepository<Study, Long> {

    /**
     * 카테고리/검색어는 선택 조건. 스터디장은 fetch join 으로 한 번에 가져온다 (N+1 방지).
     */
    @Query(value = """
            select s from Study s join fetch s.leader
            where s.hidden = false
              and (:category is null or s.category = :category)
              and (:keyword is null or lower(s.name) like lower(concat('%', :keyword, '%')))
            """,
            countQuery = """
            select count(s) from Study s
            where s.hidden = false
              and (:category is null or s.category = :category)
              and (:keyword is null or lower(s.name) like lower(concat('%', :keyword, '%')))
            """)
    Page<Study> search(@Param("category") Category category,
                       @Param("keyword") String keyword,
                       Pageable pageable);

    /**
     * 내가 아직 가입하지 않은 스터디 (모집 중인 스터디 추천)
     */
    @Query(value = """
            select s from Study s join fetch s.leader
            where s.id not in (select sm.study.id from StudyMember sm where sm.member.id = :memberId)
              and s.memberCount < s.maxMembers
              and s.hidden = false
            """,
            countQuery = """
            select count(s) from Study s
            where s.id not in (select sm.study.id from StudyMember sm where sm.member.id = :memberId)
              and s.memberCount < s.maxMembers
              and s.hidden = false
            """)
    Page<Study> findRecruiting(@Param("memberId") Long memberId, Pageable pageable);

    /**
     * 가입/탈퇴 시 인원 수를 정확하게 맞추기 위한 비관적 락 (SELECT ... FOR UPDATE)
     * 두 명이 동시에 마지막 자리에 가입해도 정원을 넘지 않는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Study s where s.id = :id")
    Optional<Study> findByIdForUpdate(@Param("id") Long id);

    @Query("select s from Study s join fetch s.leader where s.id = :id")
    Optional<Study> findWithLeaderById(@Param("id") Long id);

    List<Study> findByLeaderId(Long leaderId);

    /** 회원 탈퇴 시: 그 회원이 가입한 스터디들의 인원 수를 한 번의 UPDATE 로 감소 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Study s set s.memberCount = s.memberCount - 1
            where s.id in (select sm.study.id from StudyMember sm where sm.member.id = :memberId)
            """)
    void decreaseMemberCountOfJoinedStudies(@Param("memberId") Long memberId);

    @Query("select s from Study s join fetch s.leader where s.inviteCode = :code")
    Optional<Study> findByInviteCode(@Param("code") String code);

    boolean existsByInviteCode(String inviteCode);

    /** 추천 후보: 내가 가입하지 않았고 자리가 남은 스터디 (최근 만든 순) */
    @Query("""
            select s from Study s join fetch s.leader
            where s.id not in (select sm.study.id from StudyMember sm where sm.member.id = :memberId)
              and s.memberCount < s.maxMembers
              and s.hidden = false
            order by s.createdAt desc
            """)
    List<Study> findJoinableCandidates(@Param("memberId") Long memberId, Pageable pageable);
}
