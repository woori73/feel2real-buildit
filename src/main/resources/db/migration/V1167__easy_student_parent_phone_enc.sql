ALTER TABLE easy_students
  ADD COLUMN parent_phone_enc VARBINARY(256) NULL,
  ADD COLUMN parent_phone_last4 CHAR(4) NULL,
  ADD COLUMN parent_phone_source VARCHAR(10) NULL,
  ADD COLUMN parent_phone_consent_at DATETIME(6) NULL,
  ADD COLUMN parent_phone_updated_at DATETIME(6) NULL;
