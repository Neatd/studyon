-- 계정 보안: 로그인한 기기(세션), 2단계 인증(TOTP), 새 기기 알림

-- 갱신 토큰은 쓸 때마다 새로 바뀌므로(rotation), 한 기기의 토큰들을 session_id 로 묶는다.
-- 쓴 토큰은 바로 지우지 않고 rotated_at 을 남겨 하루 동안 두었다가, 그사이 다시 쓰이면 탈취로 보고 그 기기를 로그아웃시킨다.
ALTER TABLE refresh_tokens ADD COLUMN session_id VARCHAR(40) NULL;
ALTER TABLE refresh_tokens ADD COLUMN device VARCHAR(80) NULL;
ALTER TABLE refresh_tokens ADD COLUMN ip VARCHAR(45) NULL;
ALTER TABLE refresh_tokens ADD COLUMN session_started_at DATETIME(6) NULL;
ALTER TABLE refresh_tokens ADD COLUMN rotated_at DATETIME(6) NULL;
UPDATE refresh_tokens SET session_id = CONCAT('legacy-', id), session_started_at = created_at WHERE session_id IS NULL;
CREATE INDEX idx_refresh_tokens_session ON refresh_tokens (session_id);
CREATE INDEX idx_refresh_tokens_member ON refresh_tokens (member_id, rotated_at);

-- 2단계 인증: 비밀키는 서버 비밀값으로 암호화해 저장 (SecretBox). 켜는 중에는 pending 에 둔다
ALTER TABLE members ADD COLUMN totp_secret VARCHAR(200) NULL;
ALTER TABLE members ADD COLUMN totp_pending_secret VARCHAR(200) NULL;
ALTER TABLE members ADD COLUMN totp_enabled_at DATETIME(6) NULL;
ALTER TABLE members ADD COLUMN totp_last_step BIGINT NULL;

-- 휴대폰을 잃어버렸을 때 쓰는 복구 코드 (한 번씩만, 해시만 저장)
CREATE TABLE recovery_codes
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id  BIGINT      NOT NULL,
    code_hash  CHAR(64)    NOT NULL,
    used_at    DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_recovery_codes_member FOREIGN KEY (member_id) REFERENCES members (id)
);
CREATE INDEX idx_recovery_codes_member ON recovery_codes (member_id);

-- 로그인한 적 있는 기기 (처음 보는 기기면 알림)
CREATE TABLE known_devices
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id   BIGINT      NOT NULL,
    device_hash CHAR(64)    NOT NULL,
    label       VARCHAR(80) NOT NULL,
    first_seen  DATETIME(6) NOT NULL,
    last_seen   DATETIME(6) NOT NULL,
    CONSTRAINT fk_known_devices_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT uk_known_devices UNIQUE (member_id, device_hash)
);
