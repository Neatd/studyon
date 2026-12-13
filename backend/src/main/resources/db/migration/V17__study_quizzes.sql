-- 스터디에 공유한 문제집: 스터디원 누구나 풀 수 있고, 첫 도전 점수로 순위를 비교한다
CREATE TABLE study_quizzes
(
    id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    study_id  BIGINT       NOT NULL,
    quiz_id   BIGINT       NOT NULL,
    shared_by BIGINT       NOT NULL,
    message   VARCHAR(200) NULL,
    shared_at DATETIME(6)  NOT NULL,
    CONSTRAINT uk_study_quiz UNIQUE (study_id, quiz_id),
    CONSTRAINT fk_study_quiz_study FOREIGN KEY (study_id) REFERENCES studies (id),
    CONSTRAINT fk_study_quiz_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id)
);
CREATE INDEX idx_study_quiz_quiz ON study_quizzes (quiz_id);
-- 순위 계산: 문제집의 멤버별 풀이
CREATE INDEX idx_attempt_quiz_member ON quiz_attempts (quiz_id, member_id, id);
