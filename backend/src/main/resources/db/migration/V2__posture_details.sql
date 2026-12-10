-- 자세 인식 고도화: 세션 자세 점수 + 자세 문제 종류별 경고 횟수
ALTER TABLE study_logs ADD COLUMN posture_score INT NULL;

CREATE TABLE study_log_posture_issues
(
    study_log_id  BIGINT      NOT NULL,
    issue         VARCHAR(30) NOT NULL,
    warning_count INT         NOT NULL,
    PRIMARY KEY (study_log_id, issue),
    CONSTRAINT fk_posture_issues_log FOREIGN KEY (study_log_id) REFERENCES study_logs (id)
);
