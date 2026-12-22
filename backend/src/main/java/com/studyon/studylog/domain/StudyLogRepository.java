package com.studyon.studylog.domain;

import com.studyon.admin.DailyLearningRow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface StudyLogRepository extends JpaRepository<StudyLog, Long> {

    /** 오프라인에서 모았다 다시 보낸 기록인지 (clientId 는 회원 안에서만 유일) */
    java.util.Optional<StudyLog> findByMemberIdAndClientId(Long memberId, String clientId);

    @EntityGraph(attributePaths = "study")
    Page<StudyLog> findByMemberId(Long memberId, Pageable pageable);

    List<StudyLog> findByMemberIdAndStartedAtGreaterThanEqual(Long memberId, LocalDateTime from);

    /** 엔티티 전체가 아니라 필요한 두 컬럼만 조회 (최근 12주처럼 기간이 길 때 메모리 절약) */
    @Query("""
            select new com.studyon.studylog.domain.LogTime(l.startedAt, l.focusSeconds)
            from StudyLog l
            where l.member.id = :memberId and l.startedAt >= :from
            """)
    List<LogTime> findLogTimes(@Param("memberId") Long memberId, @Param("from") LocalDateTime from);

    @Query("""
            select new com.studyon.studylog.domain.StudyLogTotals(
                coalesce(sum(l.focusSeconds), 0L), coalesce(sum(l.postureWarnings), 0L), count(l))
            from StudyLog l
            where l.member.id = :memberId and l.startedAt >= :from
            """)
    StudyLogTotals sumByMemberSince(@Param("memberId") Long memberId, @Param("from") LocalDateTime from);

    /**
     * 기간 내 집중 시간 랭킹 (회원) — 1단계: study_logs 만으로 회원별 합계 상위 N명.
     * members 를 조인한 뒤 GROUP BY 하면 기록 수만큼 조인이 일어난다. 먼저 합산해서 N명으로 줄인 뒤
     * 닉네임은 2단계에서 N건만 PK 로 조회한다 (docs/PERFORMANCE.md).
     * (started_at, member_id, focus_seconds) 커버링 인덱스로 테이블을 읽지 않고 집계한다.
     */
    @Query("""
            select new com.studyon.studylog.domain.RankingTotal(l.member.id, sum(l.focusSeconds))
            from StudyLog l
            where l.startedAt >= :from
            group by l.member.id
            order by sum(l.focusSeconds) desc, l.member.id asc
            """)
    List<RankingTotal> rankMemberTotals(@Param("from") LocalDateTime from, Pageable pageable);

    /** 기간 내 집중 시간 랭킹 (스터디) — 스터디 화상방에서 공부한 기록만, 같은 2단계 방식 */
    @Query("""
            select new com.studyon.studylog.domain.RankingTotal(l.study.id, sum(l.focusSeconds))
            from StudyLog l
            where l.startedAt >= :from and l.study is not null
            group by l.study.id
            order by sum(l.focusSeconds) desc, l.study.id asc
            """)
    List<RankingTotal> rankStudyTotals(@Param("from") LocalDateTime from, Pageable pageable);

    /** 스터디가 삭제되어도 회원의 학습 기록은 남긴다 (스터디 연결만 끊음) */
    @Modifying(clearAutomatically = true)
    @Query("update StudyLog l set l.study = null where l.study.id = :studyId")
    void detachStudy(@Param("studyId") Long studyId);

    /** 벌크 삭제는 @ElementCollection 을 지워주지 않으므로 자세 문제 행을 먼저 지운다 (FK 위반 방지) */
    @Modifying(clearAutomatically = true)
    @Query(value = """
            delete from study_log_posture_issues
            where study_log_id in (select id from study_logs where member_id = :memberId)
            """, nativeQuery = true)
    void deletePostureIssuesByMemberId(@Param("memberId") Long memberId);

    @Modifying(clearAutomatically = true)
    @Query("delete from StudyLog l where l.member.id = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);

    @Query("""
            select l.subjectId as subjectId, sum(l.focusSeconds) as focusSeconds, count(l) as sessions
            from StudyLog l
            where l.member.id = :memberId and l.startedAt >= :from
            group by l.subjectId
            """)
    List<SubjectFocusRow> sumBySubject(@Param("memberId") Long memberId, @Param("from") LocalDateTime from);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update StudyLog l set l.subjectId = null where l.subjectId = :subjectId")
    void detachSubject(@Param("subjectId") Long subjectId);

    /** 스터디별 최근 집중 시간 합계 (추천에서 "활발한 스터디" 판단용) */
    @Query("""
            select l.study.id as studyId, sum(l.focusSeconds) as focusSeconds
            from StudyLog l
            where l.study.id in :studyIds and l.startedAt >= :from
            group by l.study.id
            """)
    List<StudyActivityRow> sumByStudies(@Param("studyIds") Collection<Long> studyIds, @Param("from") LocalDateTime from);

    /** 스터디 진행 현황: 멤버별 이번 주 / 오늘 집중 시간과 마지막 공부 시각 (한 번의 GROUP BY) */
    @Query("""
            select l.member.id as memberId,
                   sum(l.focusSeconds) as weekSeconds,
                   sum(case when l.startedAt >= :today then l.focusSeconds else 0 end) as todaySeconds,
                   max(l.endedAt) as lastStudiedAt
            from StudyLog l
            where l.member.id in :memberIds and l.startedAt >= :weekStart
            group by l.member.id
            """)
    List<MemberWeekRow> sumWeekByMembers(@Param("memberIds") Collection<Long> memberIds,
                                         @Param("weekStart") LocalDateTime weekStart,
                                         @Param("today") LocalDateTime today);

    /** 운영 지표: 날짜별 공부한 사람 수·세션 수·집중 시간·평균 자세 점수 */
    @Query("""
            select cast(l.startedAt as LocalDate) as day,
                   count(distinct l.member.id) as learners,
                   count(l) as sessions,
                   sum(l.focusSeconds) as focusSeconds,
                   avg(l.postureScore) as postureScore
            from StudyLog l where l.startedAt >= :from
            group by cast(l.startedAt as LocalDate)
            """)
    List<DailyLearningRow> dailyLearning(@Param("from") LocalDateTime from);

    /** 게임(XP): 기간 [from, to) 회원별 집중 시간 합계. memberIds 가 비면 쓰지 않는다 */
    @Query("""
            select new com.studyon.studylog.domain.RankingTotal(l.member.id, sum(l.focusSeconds))
            from StudyLog l
            where l.startedAt >= :from and l.startedAt < :to
            group by l.member.id
            """)
    List<RankingTotal> sumFocusByMember(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("""
            select new com.studyon.studylog.domain.RankingTotal(l.member.id, sum(l.focusSeconds))
            from StudyLog l
            where l.startedAt >= :from and l.startedAt < :to and l.member.id in :memberIds
            group by l.member.id
            """)
    List<RankingTotal> sumFocusByMember(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                        @Param("memberIds") Collection<Long> memberIds);

    /** 주간 리포트: 기간 [from, to) 에 기록이 있는 회원 */
    @Query("select distinct l.member.id from StudyLog l where l.startedAt >= :from and l.startedAt < :to")
    List<Long> findActiveMemberIds(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
