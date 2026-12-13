package com.studyon.push;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {

    Optional<PushSubscription> findByEndpoint(String endpoint);

    List<PushSubscription> findByMemberIdOrderByCreatedAtAsc(Long memberId);

    List<PushSubscription> findByMemberIdIn(Collection<Long> memberIds);

    @Query("select distinct s.memberId from PushSubscription s")
    List<Long> findSubscribedMemberIds();

    @Modifying(flushAutomatically = true)
    @Query("delete from PushSubscription s where s.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
