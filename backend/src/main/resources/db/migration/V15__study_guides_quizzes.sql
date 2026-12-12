-- AI 노트북: 학습 가이드(요약·핵심·용어)와 문제집
CREATE TABLE study_guides
(
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    notebook_id  BIGINT      NOT NULL,
    summary      TEXT        NOT NULL,
    key_points   TEXT        NOT NULL,
    terms        TEXT        NOT NULL,
    questions    TEXT        NOT NULL,
    generated_by VARCHAR(10) NOT NULL,
    created_at   DATETIME(6) NOT NULL,
    CONSTRAINT fk_guide_notebook FOREIGN KEY (notebook_id) REFERENCES notebooks (id)
);
CREATE INDEX idx_guide_notebook ON study_guides (notebook_id, id);

CREATE TABLE quizzes
(
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    notebook_id    BIGINT       NOT NULL,
    member_id      BIGINT       NOT NULL,
    title          VARCHAR(100) NOT NULL,
    difficulty     VARCHAR(10)  NOT NULL,
    question_count INT          NOT NULL,
    generated_by   VARCHAR(10)  NOT NULL,
    created_at     DATETIME(6)  NOT NULL,
    CONSTRAINT fk_quiz_notebook FOREIGN KEY (notebook_id) REFERENCES notebooks (id),
    CONSTRAINT fk_quiz_member FOREIGN KEY (member_id) REFERENCES members (id)
);
CREATE INDEX idx_quiz_notebook ON quizzes (notebook_id, id);

CREATE TABLE quiz_questions
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    quiz_id     BIGINT       NOT NULL,
    seq         INT          NOT NULL,
    type        VARCHAR(20)  NOT NULL,
    question    TEXT         NOT NULL,
    choices     TEXT         NULL,
    answer      VARCHAR(300) NOT NULL,
    explanation TEXT         NULL,
    chunk_id    BIGINT       NULL,
    CONSTRAINT fk_question_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id)
);
CREATE INDEX idx_question_quiz ON quiz_questions (quiz_id, seq);

CREATE TABLE quiz_attempts
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    quiz_id    BIGINT      NOT NULL,
    member_id  BIGINT      NOT NULL,
    score      INT         NOT NULL,
    total      INT         NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_attempt_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id)
);
CREATE INDEX idx_attempt_quiz ON quiz_attempts (quiz_id, id);
CREATE INDEX idx_attempt_member ON quiz_attempts (member_id, created_at);

CREATE TABLE quiz_attempt_answers
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    attempt_id  BIGINT       NOT NULL,
    question_id BIGINT       NOT NULL,
    answer      VARCHAR(500) NULL,
    correct     BOOLEAN      NOT NULL,
    CONSTRAINT fk_answer_attempt FOREIGN KEY (attempt_id) REFERENCES quiz_attempts (id)
);
CREATE INDEX idx_answer_attempt ON quiz_attempt_answers (attempt_id);
