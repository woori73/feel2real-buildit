-- 자동 제작 연결(원장 결정 2026-12-11). 원장이 F2R 화면에 두 값(Claude 토큰·GitHub 토큰)을 한 번 붙여 넣으면
-- 서버가 작업자 저장소 secret 등록·작업 호출을 맡는다. 두 값은 코디 금고 키(CODI_VAULT_KEY, AES-256-GCM)로 봉인해 저장한다.
CREATE TABLE `codi_worker_connections` (
    `user_id`             BIGINT        NOT NULL,
    `claude_token_sealed` TEXT          NOT NULL,
    `github_token_sealed` TEXT          NOT NULL,
    `status`              VARCHAR(20)   NOT NULL,   -- CONNECTED / DISCONNECTED
    `status_reason`       VARCHAR(200)  NULL,       -- 끊긴 이유 한 줄(값·토큰 없음)
    `secret_synced_at`    DATETIME      NULL,       -- 작업자 저장소 CLAUDE_CODE_OAUTH_TOKEN 등록 시각
    `test_sent_at`        DATETIME      NULL,       -- 「시험 실행」 호출 시각
    `test_passed_at`      DATETIME      NULL,       -- 시험 작업 세션이 성공을 알린 시각
    `updated_at`          DATETIME      NOT NULL,
    PRIMARY KEY (`user_id`),
    CONSTRAINT `fk_codi_worker_connections_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 작업마다 서버가 만드는 짧은 작업 열쇠(약 3시간). 원문은 client_payload로만 나가고 여기에는 SHA-256만 남긴다.
-- 작업이 끝나거나(완료·실패·취소) 만료되면 무효. job_id는 coord_jobs.job_id 또는 시험 작업(TEST-…).
CREATE TABLE `codi_worker_job_tokens` (
    `token_hash`   CHAR(64)     NOT NULL,
    `grant_key`    VARCHAR(36)  NOT NULL,           -- MCP 감사 기록용 연결 id(w-…)
    `job_id`       VARCHAR(41)  NOT NULL,
    `kind`         VARCHAR(20)  NOT NULL,           -- PC_TASK / LECTURE / TEST
    `user_id`      BIGINT       NOT NULL,           -- 연결 주인(관리자)
    `academy_id`   BIGINT       NOT NULL,           -- 그 작업의 학원
    `expires_at`   DATETIME     NOT NULL,
    `revoked_at`   DATETIME     NULL,
    `created_at`   DATETIME     NOT NULL,
    PRIMARY KEY (`token_hash`),
    UNIQUE KEY `uk_codi_worker_job_tokens_grant` (`grant_key`),
    INDEX `idx_codi_worker_job_tokens_job` (`job_id`),
    CONSTRAINT `fk_codi_worker_job_tokens_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
