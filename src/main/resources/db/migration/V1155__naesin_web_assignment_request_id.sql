-- Existing rows and coordinator assignments leave web_request_id NULL.
-- MySQL allows multiple NULLs in a unique key, so existing rows require no backfill.
ALTER TABLE tp_exam_assignments
  ADD COLUMN web_request_id VARCHAR(36) NULL,
  ADD COLUMN web_request_hash VARCHAR(64) NULL,
  ADD UNIQUE KEY uk_tp_web_assignment_request (business_id, created_by, web_request_id);
