-- 클라우드 작업자 열쇠(원장 결정 2026-12-11). GitHub Actions Claude 작업 세션이 F2R MCP 제작 대기열 도구만 쓰게 한다.
-- 열쇠 값은 저장하지 않고 SHA-256(token_hash)만 남긴다. 폐기 = revoked_at 설정(행은 지우지 않음).
-- user_role·credential_stamp가 만든 때와 달라지면(역할·비밀번호 변경) 열쇠는 무효다.
CREATE TABLE `mcp_worker_credentials` (
    `id`               BIGINT       NOT NULL AUTO_INCREMENT,
    `user_id`          BIGINT       NOT NULL,
    `token_hash`       CHAR(64)     NOT NULL,
    `label`            VARCHAR(60)  NOT NULL,
    `user_role`        VARCHAR(16)  NOT NULL,
    `credential_stamp` VARCHAR(64)  NOT NULL,
    `created_at`       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `last_used_at`     TIMESTAMP    NULL,
    `revoked_at`       TIMESTAMP    NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_mcp_worker_credentials_hash` (`token_hash`),
    INDEX `idx_mcp_worker_credentials_user` (`user_id`),
    CONSTRAINT `fk_mcp_worker_credentials_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
