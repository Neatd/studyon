-- 제품 지표(운영 → 제품 지표): 회원이 어느 날 왔고(VISIT) 그날 무엇을 했는지(FOCUS·NOTEBOOK…)를 하루 한 줄씩.
-- 요청마다 쓰지 않고 (회원, 날짜, 기능)당 한 번만 기록한다 (ActivityTracker 가 메모리에서 거름).
-- 재방문율·퍼널·기능 사용률을 이 표 하나로 계산한다. 탈퇴하면 함께 지워진다.
CREATE TABLE member_activity
(
    member_id BIGINT      NOT NULL,
    active_on DATE        NOT NULL,
    feature   VARCHAR(16) NOT NULL,
    PRIMARY KEY (member_id, active_on, feature),
    CONSTRAINT fk_member_activity_member FOREIGN KEY (member_id) REFERENCES members (id) ON DELETE CASCADE
);

-- 날짜 구간으로 읽는다 (최근 9주)
CREATE INDEX idx_member_activity_day ON member_activity (active_on, feature);

-- 지난 기록으로 채워 두기: 집중 기록, 글쓰기, 마지막 로그인. 배포 첫날부터 추세가 보이게.
INSERT INTO member_activity (member_id, active_on, feature)
SELECT DISTINCT member_id, CAST(started_at AS DATE), 'FOCUS' FROM study_logs;

INSERT INTO member_activity (member_id, active_on, feature)
SELECT DISTINCT author_id, CAST(created_at AS DATE), 'STUDY' FROM posts;

INSERT INTO member_activity (member_id, active_on, feature)
SELECT member_id, active_on, 'VISIT'
FROM (SELECT member_id, CAST(started_at AS DATE) AS active_on FROM study_logs
      UNION
      SELECT author_id, CAST(created_at AS DATE) FROM posts
      UNION
      SELECT id, CAST(last_login_at AS DATE) FROM members WHERE last_login_at IS NOT NULL
      UNION
      SELECT id, CAST(created_at AS DATE) FROM members) visits;
