-- 약관 동의 기록 (언제, 어떤 버전에 동의했는지)
ALTER TABLE members ADD COLUMN terms_version VARCHAR(20) NULL;
ALTER TABLE members ADD COLUMN terms_agreed_at DATETIME(6) NULL;
ALTER TABLE members ADD COLUMN marketing_agreed BOOLEAN NOT NULL DEFAULT FALSE;
