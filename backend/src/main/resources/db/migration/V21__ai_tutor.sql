-- AI 튜터 심화
-- 1) 문제마다 묻는 핵심 개념 (개념별 숙련도 지도). 예전 문제는 NULL → 정답이 짧으면 정답을 개념으로 본다
ALTER TABLE quiz_questions ADD COLUMN concept VARCHAR(60) NULL;
-- 2) 오답 원인 분석 결과 (한 번 만들면 다시 AI 를 부르지 않는다)
ALTER TABLE quiz_attempt_answers ADD COLUMN feedback TEXT NULL;
-- 3) 노트북 대화의 튜터 모드: 답 대신 질문으로 이끌기. 오프라인 튜터가 낸 빈칸의 정답(사용자에게는 숨김)
ALTER TABLE notebook_messages ADD COLUMN mode VARCHAR(10) NULL;
ALTER TABLE notebook_messages ADD COLUMN tutor_answer VARCHAR(100) NULL;
