-- 소셜 로그인: 가입 경로(LOCAL/GOOGLE/KAKAO)와 공급자 쪽 사용자 id
ALTER TABLE members ADD COLUMN provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL';
ALTER TABLE members ADD COLUMN provider_id VARCHAR(100) NULL;
CREATE UNIQUE INDEX uk_members_provider ON members (provider, provider_id);
