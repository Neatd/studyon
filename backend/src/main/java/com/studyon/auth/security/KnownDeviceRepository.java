package com.studyon.auth.security;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface KnownDeviceRepository extends JpaRepository<KnownDevice, Long> {

    Optional<KnownDevice> findByMemberIdAndDeviceHash(Long memberId, String deviceHash);

    boolean existsByMemberId(Long memberId);

    @Modifying(clearAutomatically = true)
    @Query("delete from KnownDevice d where d.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
