-- 랭킹 쿼리용 커버링 인덱스 (docs/PERFORMANCE.md 에 측정 결과)
-- 랭킹은 "기간 안의 기록을 회원/스터디별로 합산"한다. (started_at, member_id, focus_seconds) 순서면
-- 기간 조건으로 범위를 좁힌 뒤 테이블(클러스터드 인덱스)을 읽지 않고 인덱스만으로 합산할 수 있다.
CREATE INDEX idx_study_logs_started_member_focus ON study_logs (started_at, member_id, focus_seconds);
CREATE INDEX idx_study_logs_started_study_focus ON study_logs (started_at, study_id, focus_seconds);

-- 기존 idx_study_logs_started 는 위 인덱스와 앞부분이 겹치지만, DROP INDEX 문법이 MySQL/H2(테스트) 간에 달라
-- 마이그레이션 호환성을 위해 남겨둔다 (쓰기 비용이 조금 늘 뿐 결과에는 영향 없음)

-- 스터디 게시판 최신순 목록
CREATE INDEX idx_posts_study_created ON posts (study_id, created_at);
