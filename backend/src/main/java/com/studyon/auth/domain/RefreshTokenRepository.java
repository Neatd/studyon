package com.studyon.auth.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying(clearAutomatically = true)
    @Query("delete from RefreshToken t where t.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);

    @Modifying(clearAutomatically = true)
    @Query("delete from RefreshToken t where t.expiresAt < :now")
    int deleteExpired(@Param("now") LocalDateTime now);

    /** 쓴 지 오래된 토큰 (재사용 감지 기간이 지남) */
    @Modifying(clearAutomatically = true)
    @Query("delete from RefreshToken t where t.rotatedAt is not null and t.rotatedAt < :before")
    int deleteRotatedBefore(@Param("before") LocalDateTime before);

    /** 기기마다 최신 토큰 하나씩 (= 로그인한 기기 목록) */
    @Query("select t from RefreshToken t where t.memberId = :memberId and t.rotatedAt is null and t.expiresAt > :now order by t.createdAt desc")
    List<RefreshToken> findActive(@Param("memberId") Long memberId, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true)
    @Query("delete from RefreshToken t where t.memberId = :memberId and t.sessionId = :sessionId")
    int deleteSession(@Param("memberId") Long memberId, @Param("sessionId") String sessionId);
}
