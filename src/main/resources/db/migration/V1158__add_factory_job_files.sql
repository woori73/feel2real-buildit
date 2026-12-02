ALTER TABLE coord_jobs ADD COLUMN factory_upload_claim_hash VARCHAR(64) NULL;

CREATE TABLE coord_job_files (
  file_id CHAR(36) NOT NULL PRIMARY KEY,
  job_id CHAR(36) NOT NULL,
  label VARCHAR(60) NOT NULL,
  filename VARCHAR(180) NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  size_bytes BIGINT NOT NULL,
  sha256 CHAR(64) NOT NULL,
  storage_key VARCHAR(512) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  deleted_at DATETIME(6) NULL,
  KEY idx_coord_job_files_job (job_id, deleted_at, created_at),
  CONSTRAINT fk_coord_job_files_job FOREIGN KEY (job_id) REFERENCES coord_jobs(job_id),
  CONSTRAINT ck_coord_job_files_size CHECK (size_bytes BETWEEN 1 AND 52428800)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
