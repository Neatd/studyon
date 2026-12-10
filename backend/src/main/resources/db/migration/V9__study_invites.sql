-- 스터디 초대 코드 (링크로 공유: /invite/{code})
ALTER TABLE studies ADD COLUMN invite_code VARCHAR(12) NULL;
CREATE UNIQUE INDEX uk_study_invite_code ON studies (invite_code);
