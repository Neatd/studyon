-- 과목: 회원마다 직접 만드는 공부 분류 (예: 정보처리기사 필기, 토익 RC, 알고리즘)
CREATE TABLE subjects
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id  BIGINT      NOT NULL,
    name       VARCHAR(30) NOT NULL,
    color      VARCHAR(7)  NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_subject_member_name UNIQUE (member_id, name),
    CONSTRAINT fk_subject_member FOREIGN KEY (member_id) REFERENCES members (id)
);

ALTER TABLE study_logs ADD COLUMN subject_id BIGINT NULL;
ALTER TABLE study_logs ADD CONSTRAINT fk_study_log_subject FOREIGN KEY (subject_id) REFERENCES subjects (id);
CREATE INDEX idx_study_log_member_subject ON study_logs (member_id, subject_id, started_at);

-- 시험 일정 (D-day)
CREATE TABLE exams
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id  BIGINT      NOT NULL,
    title      VARCHAR(50) NOT NULL,
    exam_date  DATE        NOT NULL,
    subject_id BIGINT      NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_exam_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_exam_subject FOREIGN KEY (subject_id) REFERENCES subjects (id) ON DELETE SET NULL
);

CREATE INDEX idx_exam_member_date ON exams (member_id, exam_date);
