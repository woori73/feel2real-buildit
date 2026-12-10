ALTER TABLE students ADD CONSTRAINT chk_students_parent_phone_ciphertext
  CHECK (parent_phone IS NULL OR (BINARY LEFT(parent_phone, 5) = 'gcm1:' AND CHAR_LENGTH(parent_phone) >= 45));
ALTER TABLE easy_students ADD CONSTRAINT chk_easy_students_parent_phone_ciphertext
  CHECK (parent_phone IS NULL OR (BINARY LEFT(parent_phone, 5) = 'gcm1:' AND CHAR_LENGTH(parent_phone) >= 45));
