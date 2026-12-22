-- 처리 한계 측정(docs/PERFORMANCE.md)에서 찾은 병목: 2년 치 기록이 있는 회원의 "내 레벨·배지"가
-- 요청마다 전체 기간의 (시작 시각, 집중 시간)을 읽는데, 기존 (member_id, started_at) 인덱스에는 집중 시간이 없어
-- 기록 수만큼 테이블을 다시 찾아갔다. 집중 시간까지 넣어 인덱스만으로 답하게 한다 (EXPLAIN: Using index).
-- 대상 쿼리: StudyLogRepository.findLogTimes, sumFocusByMember(…, memberIds), sumByMemberSince 의 집중 합계 부분
CREATE INDEX idx_study_logs_member_started_focus ON study_logs (member_id, started_at, focus_seconds);
