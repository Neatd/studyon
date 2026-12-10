package com.studyon.perf;

import com.studyon.loadtest.BulkSeeder;
import com.studyon.studylog.dto.StudyLogDtos.RankingPeriod;
import com.studyon.studylog.dto.StudyLogDtos.RankingResponse;
import com.studyon.studylog.service.StudyLogService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 랭킹 성능 측정 (./gradlew perfTest, CI 의 Performance 워크플로).
 * 실제 MySQL 8.4 에 회원 2만 · 스터디 1천 · 학습 기록 60만 건(60일)을 넣고, 같은 결과를 내는 방식들의 응답 시간을 비교한다.
 *  1) 예전 쿼리 (members 조인 후 GROUP BY) + started_at 단일 인덱스  ← V12 까지의 상태
 *  2) 예전 쿼리 + 커버링 인덱스 (V13)
 *  3) 2단계 쿼리 (study_logs 만 집계 → 상위 20명 닉네임 조회) + 커버링 인덱스  ← 현재 구현
 *  4) 3 + 60초 캐시 적중
 * 결과는 build/perf/RESULTS.md 에 표로 남긴다 (docs/PERFORMANCE.md 에 옮겨 적음).
 */
@Tag("perf")
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.cache.type=caffeine",
        "spring.cache.cache-names=rankings",
        "spring.cache.caffeine.spec=maximumSize=500,expireAfterWrite=60s"
})
@Testcontainers(disabledWithoutDocker = true)
class RankingBenchmarkTest {

    private static final int MEMBERS = 20_000;
    private static final int STUDIES = 1_000;
    private static final int LOGS = 600_000;
    private static final int WARMUP = 2;
    private static final int RUNS = 10;

    private static final String OLD_MEMBER_RANKING = """
            select m.id, m.nickname, sum(l.focus_seconds) as total
            from study_logs l join members m on m.id = l.member_id
            where l.started_at >= ?
            group by m.id, m.nickname
            order by total desc, m.id asc
            limit 20""";

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4")
            .withUrlParam("rewriteBatchedStatements", "true")
            .withCommand("--innodb-buffer-pool-size=512M");

    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired StudyLogService studyLogService;
    @Autowired CacheManager cacheManager;
    @Autowired Clock clock;

    record Row(String scenario, String period, long rowsInRange, double p50, double p95, double mean) {
    }

    @Test
    void 랭킹_쿼리_응답_시간을_방식별로_측정한다() throws IOException {
        BulkSeeder.Result seeded = new BulkSeeder(jdbc, passwordEncoder.encode("password1234"))
                .seed(MEMBERS, STUDIES, LOGS, 60, LocalDateTime.now(clock));
        jdbc.execute("analyze table study_logs, members");

        List<Row> rows = new ArrayList<>();
        List<String> explains = new ArrayList<>();
        LocalDate today = LocalDate.now(clock);

        for (RankingPeriod period : List.of(RankingPeriod.WEEK, RankingPeriod.MONTH)) {
            LocalDateTime from = period.from(today);
            long inRange = Objects.requireNonNull(jdbc.queryForObject(
                    "select count(*) from study_logs where started_at >= ?", Long.class, from));

            // 1) V12 상태: 커버링 인덱스 제거
            dropCoveringIndexes();
            explains.add(explain("V12 예전 쿼리 / " + period, OLD_MEMBER_RANKING, from));
            List<Long> oldIds = oldQueryIds(from);
            rows.add(measure("① 예전 쿼리 · 단일 인덱스 (V12)", period, inRange, () -> oldQueryIds(from)));

            // 2) 커버링 인덱스 추가
            createCoveringIndexes();
            explains.add(explain("V13 예전 쿼리 / " + period, OLD_MEMBER_RANKING, from));
            rows.add(measure("② 예전 쿼리 · 커버링 인덱스", period, inRange, () -> oldQueryIds(from)));

            // 3) 현재 구현 (캐시를 매번 비워 DB 를 실제로 조회)
            explains.add(explain("V13 2단계 쿼리(1단계) / " + period, """
                    select l.member_id, sum(l.focus_seconds) from study_logs l where l.started_at >= ?
                    group by l.member_id order by sum(l.focus_seconds) desc, l.member_id asc limit 20""", from));
            rows.add(measure("③ 2단계 쿼리 · 커버링 인덱스 (현재)", period, inRange, () -> {
                Objects.requireNonNull(cacheManager.getCache("rankings")).clear();
                return studyLogService.memberRanking(period, 20);
            }));

            // 정확성: 예전 쿼리와 같은 순위인지
            List<Long> newIds = studyLogService.memberRanking(period, 20).stream().map(RankingResponse::id).toList();
            assertThat(newIds).isEqualTo(oldIds);

            // 4) 캐시 적중
            rows.add(measure("④ 현재 + 60초 캐시 적중", period, inRange, () -> studyLogService.memberRanking(period, 20)));
        }

        write(seeded, rows, explains);
    }

    private List<Long> oldQueryIds(LocalDateTime from) {
        return jdbc.query(OLD_MEMBER_RANKING, (rs, i) -> rs.getLong(1), from);
    }

    private void dropCoveringIndexes() {
        dropIfExists("idx_study_logs_started_member_focus");
        dropIfExists("idx_study_logs_started_study_focus");
    }

    private void createCoveringIndexes() {
        jdbc.execute("create index idx_study_logs_started_member_focus on study_logs (started_at, member_id, focus_seconds)");
        jdbc.execute("create index idx_study_logs_started_study_focus on study_logs (started_at, study_id, focus_seconds)");
        jdbc.execute("analyze table study_logs");
    }

    private void dropIfExists(String index) {
        Integer exists = jdbc.queryForObject("""
                select count(*) from information_schema.statistics
                where table_schema = database() and table_name = 'study_logs' and index_name = ?""", Integer.class, index);
        if (exists != null && exists > 0) {
            jdbc.execute("drop index " + index + " on study_logs");
        }
    }

    private String explain(String title, String sql, LocalDateTime from) {
        List<Map<String, Object>> plan = jdbc.queryForList("explain " + sql, from);
        StringBuilder sb = new StringBuilder("**" + title + "**\n\n| table | type | key | rows | Extra |\n|---|---|---|---|---|\n");
        for (Map<String, Object> r : plan) {
            sb.append("| ").append(r.get("table")).append(" | ").append(r.get("type")).append(" | ").append(r.get("key"))
                    .append(" | ").append(r.get("rows")).append(" | ").append(r.get("Extra")).append(" |\n");
        }
        return sb.toString();
    }

    private Row measure(String scenario, RankingPeriod period, long inRange, Supplier<?> action) {
        for (int i = 0; i < WARMUP; i++) {
            action.get();
        }
        double[] ms = new double[RUNS];
        for (int i = 0; i < RUNS; i++) {
            long t = System.nanoTime();
            action.get();
            ms[i] = (System.nanoTime() - t) / 1_000_000.0;
        }
        Arrays.sort(ms);
        double mean = Arrays.stream(ms).average().orElse(0);
        Row row = new Row(scenario, period.name(), inRange, ms[RUNS / 2], ms[(int) Math.ceil(RUNS * 0.95) - 1], mean);
        System.out.printf("[perf] %s %s p50=%.1fms p95=%.1fms%n", scenario, period, row.p50(), row.p95());
        return row;
    }

    private void write(BulkSeeder.Result seeded, List<Row> rows, List<String> explains) throws IOException {
        StringBuilder md = new StringBuilder();
        md.append("## 랭킹 성능 측정 결과\n\n");
        md.append("- 데이터: 회원 %,d · 스터디 %,d · 학습 기록 %,d건 (최근 60일), 생성 %.1f초 (JDBC 배치)%n"
                .formatted(seeded.members(), seeded.studies(), seeded.studyLogs(), seeded.elapsedMillis() / 1000.0));
        md.append("- 환경: GitHub Actions ubuntu-latest, MySQL 8.4 (Testcontainers), 반복 %d회 (워밍업 %d회 제외)%n%n".formatted(RUNS, WARMUP));
        md.append("| 방식 | 기간 | 기간 내 기록 | p50 (ms) | p95 (ms) | 평균 (ms) |\n|---|---|---:|---:|---:|---:|\n");
        for (Row r : rows) {
            md.append("| %s | %s | %,d | %.1f | %.1f | %.1f |%n".formatted(r.scenario(), r.period(), r.rowsInRange(), r.p50(), r.p95(), r.mean()));
        }
        md.append("\n### 실행 계획 (EXPLAIN)\n\n");
        explains.forEach(e -> md.append(e).append('\n'));
        Path out = Path.of("build/perf/RESULTS.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, md.toString());
        System.out.println(md);
    }
}
