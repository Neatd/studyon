package com.studyon.member.domain;

import com.studyon.admin.DailyCountRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {

    Optional<Member> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<Member> findByProviderAndProviderId(AuthProvider provider, String providerId);

    long countByLastLoginAtAfter(LocalDateTime after);

    /** 운영 지표: 날짜별 가입자 수 */
    @Query("""
            select cast(m.createdAt as LocalDate) as day, count(m) as count
            from Member m where m.createdAt >= :from
            group by cast(m.createdAt as LocalDate)
            """)
    List<DailyCountRow> countSignupsByDay(@Param("from") LocalDateTime from);
}
