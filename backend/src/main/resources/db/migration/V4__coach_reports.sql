-- AI 학습 코치 리포트 (생성 이력 + 하루 생성 횟수 제한에 사용)
CREATE TABLE coach_reports
(
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    member_id      BIGINT       NOT NULL,
    source         VARCHAR(10)  NOT NULL,
    model          VARCHAR(60)  NULL,
    headline       VARCHAR(300) NOT NULL,
    summary        TEXT         NOT NULL,
    strengths      TEXT         NOT NULL,
    improvements   TEXT         NOT NULL,
    posture_tips   TEXT         NOT NULL,
    next_week_plan TEXT         NOT NULL,
    created_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_coach_reports_member FOREIGN KEY (member_id) REFERENCES members (id)
);
CREATE INDEX idx_coach_reports_member_created ON coach_reports (member_id, created_at);
