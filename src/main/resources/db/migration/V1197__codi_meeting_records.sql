CREATE TABLE codi_plan_forms (
  id VARCHAR(36) PRIMARY KEY, owner_id BIGINT NOT NULL, academy_id BIGINT NOT NULL,
  business_id BIGINT NOT NULL, template LONGBLOB NOT NULL, revision INT NOT NULL DEFAULT 0,
  series_key VARCHAR(100) NOT NULL, uploaded DATETIME(6) NOT NULL, confirmed BOOLEAN NOT NULL,
  profile_json LONGTEXT NOT NULL, INDEX ix_form_edition(owner_id,academy_id,business_id,series_key,uploaded)
);
CREATE TABLE codi_plan_versions (
  id VARCHAR(36) PRIMARY KEY, form_id VARCHAR(36) NOT NULL, revision INT NOT NULL,
  changes_json LONGTEXT NOT NULL, evidence_json LONGTEXT NOT NULL,
  UNIQUE (form_id, revision), FOREIGN KEY (form_id) REFERENCES codi_plan_forms(id) ON DELETE CASCADE
);
CREATE TABLE codi_record_jobs (
  id VARCHAR(36) PRIMARY KEY, owner_id BIGINT NOT NULL, academy_id BIGINT NOT NULL, business_id BIGINT NOT NULL,
  form_id VARCHAR(36), form_revision INT NOT NULL, format VARCHAR(5) NOT NULL, media_bytes BIGINT NOT NULL,
  phase VARCHAR(20) NOT NULL, consent_at DATETIME(6) NOT NULL, next_poll DATETIME(6) NOT NULL, seen_at DATETIME(6),
  upload_id VARCHAR(1024), lease_id VARCHAR(36), report_json LONGTEXT, applied_revision INT,
  INDEX ix_record_due(phase,next_poll), INDEX ix_record_owner(owner_id,academy_id,business_id,consent_at)
);
