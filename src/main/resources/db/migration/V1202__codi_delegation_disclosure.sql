ALTER TABLE codi_delegations
    ADD COLUMN approved_at DATETIME(6) NULL,
    ADD COLUMN shared_at DATETIME(6) NULL,
    ADD COLUMN consent_id CHAR(36) NULL,
    ADD COLUMN disclosed_fields VARCHAR(160) NULL;
