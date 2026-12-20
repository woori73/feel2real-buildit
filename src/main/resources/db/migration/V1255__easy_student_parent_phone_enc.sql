-- 학부모 번호 암호화 저장(원장 승인 2026-12-20). 평문 parent_phone은 앱이 암호화로 옮긴 뒤 다음 마이그레이션에서 지운다.
ALTER TABLE easy_students
  ADD COLUMN parent_phone_enc VARBINARY(256) NULL,
  ADD COLUMN parent_phone_last4 CHAR(4) NULL,
  ADD COLUMN parent_phone_hash CHAR(64) NULL,
  ADD COLUMN parent_phone_source VARCHAR(10) NULL,
  ADD COLUMN parent_phone_consent VARCHAR(40) NULL,
  ADD COLUMN parent_phone_consent_at DATETIME(6) NULL,
  ADD COLUMN parent_phone_updated_at DATETIME(6) NULL;
