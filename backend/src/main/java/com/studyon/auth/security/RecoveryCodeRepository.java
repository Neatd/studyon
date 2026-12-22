package com.studyon.auth.security;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RecoveryCodeRepository extends JpaRepository<RecoveryCode, Long> {

    Optional<RecoveryCode> findByMemberIdAndCodeHashAndUsedAtIsNull(Long memberId, String codeHash);

    long countByMemberIdAndUsedAtIsNull(Long memberId);

    @Modifying(clearAutomatically = true)
    @Query("delete from RecoveryCode c where c.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
