-- 함께 집중(공용 뽀모도로): 시작 시각과 설정만 저장하고, 지금이 몇 라운드의 집중/휴식인지는 계산한다
CREATE TABLE study_together_sessions
(
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    study_id      BIGINT      NOT NULL,
    host_id       BIGINT      NOT NULL,
    focus_minutes INT         NOT NULL,
    break_minutes INT         NOT NULL,
    rounds        INT         NOT NULL,
    started_at    DATETIME(6) NOT NULL,
    ended_at      DATETIME(6),
    CONSTRAINT fk_together_study FOREIGN KEY (study_id) REFERENCES studies (id)
);
CREATE INDEX idx_together_study ON study_together_sessions (study_id, id);
