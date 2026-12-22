-- 오프라인 집중 모드: 브라우저가 기록마다 만든 번호(UUID). 연결이 끊겼다 이어지며 같은 기록을 두 번 보내도
-- 한 번만 저장되게 한다 (같은 번호가 오면 처음 저장한 기록을 그대로 돌려줌). 예전 기록·다른 경로는 NULL.
ALTER TABLE study_logs ADD COLUMN client_id VARCHAR(36) NULL;
CREATE UNIQUE INDEX uk_study_logs_member_client ON study_logs (member_id, client_id);
