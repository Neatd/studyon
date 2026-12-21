-- 게임 요소: XP·레벨은 기존 기록에서 계산하므로 저장하지 않는다. 배지는 "언제 받았는지"와 새 배지 알림을 위해 저장
CREATE TABLE member_badges
(
    id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id BIGINT      NOT NULL,
    code      VARCHAR(30) NOT NULL,
    earned_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_member_badge UNIQUE (member_id, code)
);

-- 스터디 챌린지: 기간 동안 각자 목표(집중 분·문제집·복습 카드·XP)를 채우기
CREATE TABLE study_challenges
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    study_id   BIGINT      NOT NULL,
    creator_id BIGINT      NOT NULL,
    title      VARCHAR(60) NOT NULL,
    metric     VARCHAR(20) NOT NULL,
    target     INT         NOT NULL,
    start_date DATE        NOT NULL,
    end_date   DATE        NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_challenge_study FOREIGN KEY (study_id) REFERENCES studies (id)
);
CREATE INDEX idx_challenge_study ON study_challenges (study_id, end_date);

-- 리그: 이번 주 회원별 문제집 풀이 집계
CREATE INDEX idx_attempt_created ON quiz_attempts (created_at, member_id);
CREATE INDEX idx_review_time ON flashcard_reviews (reviewed_at, member_id);
