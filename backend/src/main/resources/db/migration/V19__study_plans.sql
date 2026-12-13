-- 회원마다 최근 7일 학습 계획 하나 (다시 만들면 덮어씀). 내용은 PlanCodec 줄 형식
CREATE TABLE study_plans
(
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id    BIGINT      NOT NULL,
    content      TEXT        NOT NULL,
    generated_by VARCHAR(10) NOT NULL,
    created_at   DATETIME(6) NOT NULL,
    CONSTRAINT uk_study_plans_member UNIQUE (member_id)
);
