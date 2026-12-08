-- 코디 금고: 비밀번호·카드·공동인증서. 학원(academy) 단위. 값은 서버 키(AES-GCM) 암호문만 저장한다.
CREATE TABLE codi_vault_settings (
  academy_id BIGINT PRIMARY KEY,
  password_enabled BOOLEAN NOT NULL DEFAULT FALSE,
  card_enabled BOOLEAN NOT NULL DEFAULT FALSE,
  certificate_enabled BOOLEAN NOT NULL DEFAULT FALSE,
  updated_by BIGINT NOT NULL,
  updated_at DATETIME(6) NOT NULL
);

CREATE TABLE codi_vault_items (
  id VARCHAR(36) PRIMARY KEY,
  academy_id BIGINT NOT NULL,
  kind VARCHAR(16) NOT NULL,
  label VARCHAR(60) NOT NULL,
  hint VARCHAR(40) NOT NULL,
  expires_on DATE NULL,
  key_version INT NOT NULL,
  cipher_text MEDIUMTEXT NOT NULL,
  created_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  last_used_at DATETIME(6) NULL,
  INDEX codi_vault_item_academy (academy_id, kind, created_at)
);

CREATE TABLE codi_vault_events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  academy_id BIGINT NOT NULL,
  item_id VARCHAR(36) NULL,
  kind VARCHAR(16) NULL,
  label VARCHAR(60) NULL,
  action VARCHAR(16) NOT NULL,
  purpose VARCHAR(40) NULL,
  job_id VARCHAR(36) NULL,
  actor VARCHAR(80) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  INDEX codi_vault_event_academy (academy_id, created_at)
);

CREATE TABLE codi_vault_devices (
  id VARCHAR(36) PRIMARY KEY,
  academy_id BIGINT NOT NULL,
  name VARCHAR(40) NOT NULL,
  token_hash CHAR(64) NOT NULL UNIQUE,
  created_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  last_used_at DATETIME(6) NULL,
  revoked_at DATETIME(6) NULL,
  INDEX codi_vault_device_academy (academy_id)
);
