-- AI 노트북: 내 자료(PDF·텍스트)를 올려 두고 자료에 근거해 질문하고 문제를 만든다
CREATE TABLE notebooks
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id   BIGINT       NOT NULL,
    title       VARCHAR(100) NOT NULL,
    emoji       VARCHAR(8)   NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    CONSTRAINT fk_notebook_member FOREIGN KEY (member_id) REFERENCES members (id)
);
CREATE INDEX idx_notebook_member ON notebooks (member_id, updated_at);

-- 원본 PDF 는 저장하지 않고 추출한 텍스트만 조각(chunk)으로 저장한다 (저장 공간·개인정보)
CREATE TABLE notebook_sources
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    notebook_id BIGINT       NOT NULL,
    title       VARCHAR(200) NOT NULL,
    type        VARCHAR(10)  NOT NULL,
    page_count  INT          NOT NULL,
    char_count  INT          NOT NULL,
    extraction  VARCHAR(10)  NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    CONSTRAINT fk_source_notebook FOREIGN KEY (notebook_id) REFERENCES notebooks (id)
);
CREATE INDEX idx_source_notebook ON notebook_sources (notebook_id);

CREATE TABLE source_chunks
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    source_id   BIGINT  NOT NULL,
    notebook_id BIGINT  NOT NULL,
    seq         INT     NOT NULL,
    page_from   INT     NOT NULL,
    page_to     INT     NOT NULL,
    content     TEXT    NOT NULL,
    CONSTRAINT fk_chunk_source FOREIGN KEY (source_id) REFERENCES notebook_sources (id)
);
CREATE INDEX idx_chunk_notebook ON source_chunks (notebook_id, source_id, seq);

CREATE TABLE notebook_messages
(
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    notebook_id BIGINT      NOT NULL,
    role        VARCHAR(10) NOT NULL,
    content     TEXT        NOT NULL,
    citations   TEXT        NULL,
    generated_by VARCHAR(10) NULL,
    created_at  DATETIME(6) NOT NULL,
    CONSTRAINT fk_message_notebook FOREIGN KEY (notebook_id) REFERENCES notebooks (id)
);
CREATE INDEX idx_message_notebook ON notebook_messages (notebook_id, id);

-- AI 호출 기록 (회원당 하루 한도 계산)
CREATE TABLE ai_usage
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id  BIGINT      NOT NULL,
    feature    VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_ai_usage_member FOREIGN KEY (member_id) REFERENCES members (id)
);
CREATE INDEX idx_ai_usage_member ON ai_usage (member_id, created_at);
