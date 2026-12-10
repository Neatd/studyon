-- 학습 목표: 하루 목표 집중 시간(분)
ALTER TABLE members ADD COLUMN daily_goal_minutes INT NOT NULL DEFAULT 120;
