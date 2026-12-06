CREATE TABLE codi_inbox_items (
 id VARCHAR(36) PRIMARY KEY, owner_id BIGINT NOT NULL, academy_id BIGINT NULL,
 kind VARCHAR(24) NOT NULL, title VARCHAR(180) NOT NULL, note VARCHAR(2000) NOT NULL,
 client_name VARCHAR(160) NOT NULL, filename VARCHAR(180) NOT NULL, storage_key VARCHAR(1024),
 byte_size BIGINT NOT NULL, state VARCHAR(16) NOT NULL, received_at DATETIME(6) NOT NULL, discarded_at DATETIME(6),
 purpose VARCHAR(16), job_id VARCHAR(36), INDEX inbox_owner (owner_id,academy_id,received_at),
 INDEX inbox_cleanup (state,discarded_at)
);
CREATE TABLE codi_inbox_addresses (
 academy_id BIGINT PRIMARY KEY, owner_id BIGINT NOT NULL, local_part VARCHAR(64) NOT NULL UNIQUE,
 quota_day DATE, messages_today INT NOT NULL DEFAULT 0
);
CREATE TABLE codi_inbox_mail_receipts (
 message_id VARCHAR(120) PRIMARY KEY, received_at DATETIME(6) NOT NULL
);
