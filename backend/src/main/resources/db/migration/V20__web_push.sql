-- 웹 푸시 구독 (브라우저·기기마다 하나)
CREATE TABLE push_subscriptions
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id  BIGINT       NOT NULL,
    endpoint   VARCHAR(600) NOT NULL,
    p256dh     VARCHAR(200) NOT NULL,
    auth       VARCHAR(100) NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    CONSTRAINT uk_push_endpoint UNIQUE (endpoint)
);
CREATE INDEX idx_push_member ON push_subscriptions (member_id);

-- 서버가 스스로 만들어 두는 설정 (예: VAPID 키 — 환경변수로 주지 않으면 처음 한 번 생성해 계속 쓴다)
CREATE TABLE app_settings
(
    setting_name  VARCHAR(64) PRIMARY KEY,
    setting_value TEXT        NOT NULL -- value·name 은 H2 예약어라 피한다
);
