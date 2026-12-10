CREATE TABLE codi_vault_daily_notices (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    academy_id BIGINT NOT NULL,
    site VARCHAR(253) NOT NULL,
    notice_day DATE NOT NULL,
    event_count BIGINT NOT NULL,
    blocked_count BIGINT NOT NULL,
    next_attempt_at DATETIME(6) NOT NULL,
    sent_at DATETIME(6) NULL,
    UNIQUE KEY codi_vault_notice_group (academy_id, site, notice_day),
    INDEX codi_vault_notice_delivery (sent_at, next_attempt_at, id)
);
