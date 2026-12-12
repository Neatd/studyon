-- 플래시카드 (간격 반복 SM-2). 노트북에서 만든 카드 + 틀린 문제로 만든 오답 카드 + 직접 만든 카드
CREATE TABLE flashcards
(
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id          BIGINT       NOT NULL,
    notebook_id        BIGINT       NULL,
    front              TEXT         NOT NULL,
    back               TEXT         NOT NULL,
    origin             VARCHAR(10)  NOT NULL,
    source_question_id BIGINT       NULL,
    due_at             DATETIME(6)  NOT NULL,
    interval_days      INT          NOT NULL,
    ease               DOUBLE       NOT NULL,
    reps               INT          NOT NULL,
    lapses             INT          NOT NULL,
    last_reviewed_at   DATETIME(6)  NULL,
    created_at         DATETIME(6)  NOT NULL,
    CONSTRAINT fk_card_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT uk_card_question UNIQUE (member_id, source_question_id)
);
-- "지금 복습할 카드" = member_id 로 좁히고 due_at 범위 → 인덱스만으로
CREATE INDEX idx_card_due ON flashcards (member_id, due_at);
CREATE INDEX idx_card_notebook ON flashcards (notebook_id);

CREATE TABLE flashcard_reviews
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    card_id     BIGINT      NOT NULL,
    member_id   BIGINT      NOT NULL,
    grade       VARCHAR(10) NOT NULL,
    reviewed_at DATETIME(6) NOT NULL
);
CREATE INDEX idx_review_member ON flashcard_reviews (member_id, reviewed_at);
