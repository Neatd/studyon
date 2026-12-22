package com.studyon.admin.product;

import com.studyon.admin.product.ProductMetrics.Activity;
import com.studyon.admin.product.ProductMetrics.Report;
import com.studyon.admin.product.ProductMetrics.Signup;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 운영 → 제품 지표. 최근 약 8주의 가입과 활동(member_activity)을 읽어 ProductMetrics 로 계산한다.
 * 읽는 줄 수 ≈ 활성 회원 × 활동한 날 × 쓴 기능 수 (운영자만, 열 때 한 번이라 캐시하지 않음)
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductMetricsService {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public Report report() {
        LocalDate today = LocalDate.now(clock);
        LocalDate since = ProductMetrics.since(today);
        List<Signup> signups = jdbc.query(
                "select id, created_at from members where created_at >= ?",
                (rs, i) -> new Signup(rs.getLong(1), rs.getObject(2, LocalDateTime.class).toLocalDate()),
                since.atStartOfDay());
        List<Activity> activities = jdbc.query(
                "select member_id, active_on, feature from member_activity where active_on >= ?",
                (rs, i) -> toActivity(rs.getLong(1), rs.getObject(2, LocalDate.class), rs.getString(3)),
                since);
        return ProductMetrics.compute(today, signups,
                activities.stream().filter(java.util.Objects::nonNull).toList());
    }

    private static Activity toActivity(long memberId, LocalDate day, String feature) {
        try {
            return new Activity(memberId, day, ActivityFeature.valueOf(feature));
        } catch (IllegalArgumentException retired) {
            return null; // 없어진 기능 이름은 건너뜀
        }
    }
}
