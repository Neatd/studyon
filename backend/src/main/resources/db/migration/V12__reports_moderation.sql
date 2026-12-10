-- 신고 / 숨김 (운영자 검토) / 마지막 로그인 (활성 사용자 지표)
ALTER TABLE posts ADD COLUMN hidden BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE studies ADD COLUMN hidden BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE members ADD COLUMN last_login_at DATETIME(6) NULL;

CREATE TABLE reports
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    reporter_id BIGINT       NOT NULL,
    target_type VARCHAR(20)  NOT NULL,
    target_id   BIGINT       NOT NULL,
    reason      VARCHAR(20)  NOT NULL,
    detail      VARCHAR(500) NULL,
    status      VARCHAR(20)  NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    resolved_at DATETIME(6)  NULL,
    CONSTRAINT uk_report_once UNIQUE (reporter_id, target_type, target_id),
    CONSTRAINT fk_report_reporter FOREIGN KEY (reporter_id) REFERENCES members (id)
);

CREATE INDEX idx_report_status_created ON reports (status, created_at);
CREATE INDEX idx_report_target ON reports (target_type, target_id, status);
CREATE INDEX idx_member_last_login ON members (last_login_at);
