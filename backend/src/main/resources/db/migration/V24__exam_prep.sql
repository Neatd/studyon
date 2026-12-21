-- 시험 대비 모드: 시험 범위가 되는 AI 노트북 (노트북을 지우면 연결만 끊긴 것으로 본다)
ALTER TABLE exams ADD COLUMN notebook_id BIGINT NULL;

-- 시험별 모의고사 회차. 문제집이 지워지면 화면에서 빼고 보여 준다
CREATE TABLE exam_mocks
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    exam_id    BIGINT      NOT NULL,
    quiz_id    BIGINT      NOT NULL,
    round_no   INT         NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_exam_mock_exam FOREIGN KEY (exam_id) REFERENCES exams (id) ON DELETE CASCADE
);
CREATE INDEX idx_exam_mock_exam ON exam_mocks (exam_id, round_no);
