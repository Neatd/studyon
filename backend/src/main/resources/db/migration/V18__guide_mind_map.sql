-- 학습 가이드에 마인드맵 ("깊이\t주제" 줄 목록). 예전 가이드는 NULL → 다시 만들면 생긴다
ALTER TABLE study_guides ADD COLUMN mind_map TEXT NULL;
