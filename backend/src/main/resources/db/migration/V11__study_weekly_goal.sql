-- 스터디 주간 목표: 멤버 한 명이 일주일(월~일) 동안 채울 공부 시간 (분). NULL 이면 목표 없음
ALTER TABLE studies ADD COLUMN weekly_goal_minutes INT NULL;
