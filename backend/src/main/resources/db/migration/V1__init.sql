-- StudyOn 초기 스키마
-- MySQL 8 과 H2(MySQL 모드) 양쪽에서 동작하도록 표준적인 문법만 사용

CREATE TABLE members
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    email      VARCHAR(100) NOT NULL,
    password   VARCHAR(100) NOT NULL,
    nickname   VARCHAR(30)  NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_members_email UNIQUE (email)
);

CREATE TABLE member_interests
(
    member_id BIGINT      NOT NULL,
    category  VARCHAR(30) NOT NULL,
    PRIMARY KEY (member_id, category),
    CONSTRAINT fk_member_interests_member FOREIGN KEY (member_id) REFERENCES members (id)
);

CREATE TABLE refresh_tokens
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    member_id  BIGINT      NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_member FOREIGN KEY (member_id) REFERENCES members (id)
);

CREATE TABLE studies
(
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    name         VARCHAR(50)   NOT NULL,
    description  VARCHAR(1000) NOT NULL,
    category     VARCHAR(30)   NOT NULL,
    max_members  INT           NOT NULL,
    member_count INT           NOT NULL,
    leader_id    BIGINT        NOT NULL,
    created_at   DATETIME(6)   NOT NULL,
    updated_at   DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_studies_leader FOREIGN KEY (leader_id) REFERENCES members (id)
);
CREATE INDEX idx_studies_category ON studies (category);

CREATE TABLE study_members
(
    id        BIGINT      NOT NULL AUTO_INCREMENT,
    study_id  BIGINT      NOT NULL,
    member_id BIGINT      NOT NULL,
    role      VARCHAR(20) NOT NULL,
    joined_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_study_members UNIQUE (study_id, member_id),
    CONSTRAINT fk_study_members_study FOREIGN KEY (study_id) REFERENCES studies (id),
    CONSTRAINT fk_study_members_member FOREIGN KEY (member_id) REFERENCES members (id)
);
CREATE INDEX idx_study_members_member ON study_members (member_id);

CREATE TABLE posts
(
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    study_id   BIGINT       NOT NULL,
    author_id  BIGINT       NOT NULL,
    title      VARCHAR(100) NOT NULL,
    content    TEXT         NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    updated_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_posts_study FOREIGN KEY (study_id) REFERENCES studies (id),
    CONSTRAINT fk_posts_author FOREIGN KEY (author_id) REFERENCES members (id)
);
CREATE INDEX idx_posts_study ON posts (study_id);

-- 학습 기록 (집중 시간 + 자세 경고 횟수)
CREATE TABLE study_logs
(
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    member_id        BIGINT      NOT NULL,
    study_id         BIGINT      NULL,
    started_at       DATETIME(6) NOT NULL,
    ended_at         DATETIME(6) NOT NULL,
    focus_seconds    INT         NOT NULL,
    posture_warnings INT         NOT NULL,
    created_at       DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_study_logs_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_study_logs_study FOREIGN KEY (study_id) REFERENCES studies (id)
);
CREATE INDEX idx_study_logs_member_started ON study_logs (member_id, started_at);
CREATE INDEX idx_study_logs_started ON study_logs (started_at);
