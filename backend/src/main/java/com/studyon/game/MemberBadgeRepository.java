package com.studyon.game;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MemberBadgeRepository extends JpaRepository<MemberBadge, Long> {

    List<MemberBadge> findByMemberId(Long memberId);

    @Modifying(flushAutomatically = true)
    @Query("delete from MemberBadge b where b.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
