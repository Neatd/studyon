-- 앱 안 알림 (스터디 가입, 새 글, 목표 달성 등)
CREATE TABLE notifications
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id  BIGINT       NOT NULL,
    type       VARCHAR(30)  NOT NULL,
    title      VARCHAR(100) NOT NULL,
    body       VARCHAR(300) NULL,
    link       VARCHAR(200) NULL,
    read_at    DATETIME(6)  NULL,
    created_at DATETIME(6)  NOT NULL,
    CONSTRAINT fk_notification_member FOREIGN KEY (member_id) REFERENCES members (id)
);

-- "내 알림 최신순" 과 "안 읽은 알림 수" 를 인덱스만으로 처리
CREATE INDEX idx_notification_member_created ON notifications (member_id, created_at);
CREATE INDEX idx_notification_member_unread ON notifications (member_id, read_at);
