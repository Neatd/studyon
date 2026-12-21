package com.studyon.loadtest;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * 성능 측정용 대량 데이터 생성기 (JDBC 배치 INSERT).
 * JPA 로 수십만 건을 넣으면 영속성 컨텍스트와 IDENTITY 채번 때문에 매우 느리다 → JdbcTemplate.batchUpdate 로 직접 넣는다.
 * MySQL 은 JDBC URL 에 rewriteBatchedStatements=true 를 붙이면 배치가 multi-row INSERT 로 바뀌어 수십 배 빨라진다.
 *
 * 분포: 회원 30%는 열심히(하루 2~4세션), 나머지는 가끔(주 1~3세션) 공부한다고 가정해 롱테일을 만든다.
 */
public class BulkSeeder {

    private static final int BATCH = 5_000;
    private static final String[] CATEGORIES = {"IT_PROGRAMMING", "IT", "GAME_DEV", "CREATIVE", "ACADEMICS", "CAREER", "LIFE"};

    private final JdbcTemplate jdbc;
    private final String passwordHash;
    private final SplittableRandom random = new SplittableRandom(42); // 재현 가능한 데이터

    public record Result(int members, int studies, int studyLogs, long elapsedMillis) {
    }

    public BulkSeeder(JdbcTemplate jdbc, String passwordHash) {
        this.jdbc = jdbc;
        this.passwordHash = passwordHash;
    }

    public Result seed(int memberCount, int studyCount, int targetLogs, int days, LocalDateTime now) {
        long start = System.currentTimeMillis();
        long firstMemberId = insertMembers(memberCount, now);
        long firstStudyId = insertStudies(studyCount, firstMemberId, memberCount, now);
        int logs = insertStudyLogs(targetLogs, firstMemberId, memberCount, firstStudyId, studyCount, days, now);
        return new Result(memberCount, studyCount, logs, System.currentTimeMillis() - start);
    }

    private long insertMembers(int count, LocalDateTime now) {
        Long before = jdbc.queryForObject("select coalesce(max(id), 0) from members", Long.class);
        String prefix = "load" + System.nanoTime() % 100_000 + "-";
        List<Object[]> batch = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Timestamp created = Timestamp.valueOf(now.minusDays(random.nextInt(90)).minusMinutes(random.nextInt(1440)));
            batch.add(new Object[]{prefix + i + "@load.studyon.dev", passwordHash, "학습자" + i, created, created});
            flushIfFull(batch, "insert into members (email, password, nickname, created_at, updated_at) values (?, ?, ?, ?, ?)");
        }
        flush(batch, "insert into members (email, password, nickname, created_at, updated_at) values (?, ?, ?, ?, ?)");
        return before + 1;
    }

    private long insertStudies(int count, long firstMemberId, int memberCount, LocalDateTime now) {
        Long before = jdbc.queryForObject("select coalesce(max(id), 0) from studies", Long.class);
        String sql = "insert into studies (name, description, category, max_members, member_count, leader_id, created_at, updated_at) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?)";
        List<Object[]> batch = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Timestamp created = Timestamp.valueOf(now.minusDays(random.nextInt(60)));
            batch.add(new Object[]{"스터디 " + i, "성능 측정용 스터디", CATEGORIES[i % CATEGORIES.length], 10, 1,
                    firstMemberId + random.nextInt(memberCount), created, created});
            flushIfFull(batch, sql);
        }
        flush(batch, sql);
        return before + 1;
    }

    private int insertStudyLogs(int target, long firstMemberId, int memberCount, long firstStudyId, int studyCount,
                                int days, LocalDateTime now) {
        String sql = "insert into study_logs (member_id, study_id, started_at, ended_at, focus_seconds, posture_warnings, posture_score, created_at) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?)";
        List<Object[]> batch = new ArrayList<>();
        int inserted = 0;
        while (inserted < target) {
            boolean heavy = random.nextInt(100) < 30;
            long memberId = firstMemberId + (heavy ? random.nextInt(Math.max(1, memberCount * 3 / 10)) : random.nextInt(memberCount));
            int minutes = 15 + random.nextInt(heavy ? 110 : 60);
            LocalDateTime started = now.minusDays(random.nextInt(days)).withHour(6 + random.nextInt(17)).withMinute(random.nextInt(60));
            if (started.isAfter(now)) {
                started = now.minusHours(3);
            }
            Long studyId = random.nextInt(100) < 40 ? firstStudyId + random.nextInt(studyCount) : null;
            Timestamp startTs = Timestamp.valueOf(started);
            batch.add(new Object[]{memberId, studyId, startTs, Timestamp.valueOf(started.plusMinutes(minutes)),
                    minutes * 60, random.nextInt(6), 60 + random.nextInt(40), startTs});
            inserted++;
            flushIfFull(batch, sql);
        }
        flush(batch, sql);
        return inserted;
    }

    /**
     * 오래 쓴 회원: veteran-{i}@load.studyon.dev (비밀번호 password1234), 지난 days 일 동안 하루 0~2세션.
     * 처리 한계 측정(k6 capacity.js)이 이 계정들로 로그인해서, 누적 계산(내 레벨·배지·분석)이 가장 무거운 경우를 본다.
     * 이미 있으면 건너뛴다 (로컬에서 다시 띄워도 이메일이 겹치지 않게).
     */
    public int seedVeterans(int count, int days, LocalDateTime now) {
        Integer existing = jdbc.queryForObject("select count(*) from members where email like 'veteran-%@load.studyon.dev'", Integer.class);
        if (count <= 0 || existing != null && existing > 0) {
            return 0;
        }
        Long before = jdbc.queryForObject("select coalesce(max(id), 0) from members", Long.class);
        String memberSql = "insert into members (email, password, nickname, created_at, updated_at) values (?, ?, ?, ?, ?)";
        List<Object[]> batch = new ArrayList<>();
        Timestamp joined = Timestamp.valueOf(now.minusDays(days + 1L));
        for (int i = 0; i < count; i++) {
            batch.add(new Object[]{"veteran-" + i + "@load.studyon.dev", passwordHash, "고인물" + i, joined, joined});
            flushIfFull(batch, memberSql);
        }
        flush(batch, memberSql);

        String logSql = "insert into study_logs (member_id, study_id, started_at, ended_at, focus_seconds, posture_warnings, posture_score, created_at) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?)";
        int inserted = 0;
        for (int i = 0; i < count; i++) {
            long memberId = before + 1 + i;
            for (int d = days; d >= 1; d--) {
                int sessions = random.nextInt(3); // 0~2, 평균 하루 1세션
                for (int k = 0; k < sessions; k++) {
                    int minutes = 20 + random.nextInt(70);
                    LocalDateTime started = now.minusDays(d).withHour(7 + k * 6 + random.nextInt(5)).withMinute(random.nextInt(60));
                    Timestamp startTs = Timestamp.valueOf(started);
                    batch.add(new Object[]{memberId, null, startTs, Timestamp.valueOf(started.plusMinutes(minutes)),
                            minutes * 60, random.nextInt(6), 60 + random.nextInt(40), startTs});
                    inserted++;
                    flushIfFull(batch, logSql);
                }
            }
        }
        flush(batch, logSql);
        return inserted;
    }

    private void flushIfFull(List<Object[]> batch, String sql) {
        if (batch.size() >= BATCH) {
            flush(batch, sql);
        }
    }

    private void flush(List<Object[]> batch, String sql) {
        if (!batch.isEmpty()) {
            jdbc.batchUpdate(sql, batch);
            batch.clear();
        }
    }
}
