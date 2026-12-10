CREATE TABLE codi_template_contract_members (
    academy_id BIGINT PRIMARY KEY,
    contract_id CHAR(36) NOT NULL,
    headquarters BOOLEAN NOT NULL DEFAULT FALSE,
    KEY idx_codi_template_contract (contract_id, headquarters),
    FOREIGN KEY (academy_id) REFERENCES academies(academy_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE codi_catalog_templates (
    id CHAR(36) PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    academy_id BIGINT NOT NULL,
    kind VARCHAR(24) NOT NULL,
    outline JSON NOT NULL,
    visibility VARCHAR(16) NOT NULL DEFAULT 'PRIVATE',
    revised_at DATETIME(6) NOT NULL,
    KEY idx_codi_templates_visibility (visibility, revised_at),
    KEY idx_codi_templates_academy (academy_id, owner_id),
    FOREIGN KEY (owner_id) REFERENCES users(user_id) ON DELETE CASCADE,
    FOREIGN KEY (academy_id) REFERENCES academies(academy_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE codi_catalog_template_copies (
    id CHAR(36) PRIMARY KEY,
    academy_id BIGINT NOT NULL,
    owner_id BIGINT NOT NULL,
    source_id CHAR(36) NOT NULL,
    kind VARCHAR(24) NOT NULL,
    body TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    KEY idx_codi_template_copies (academy_id, owner_id, created_at),
    KEY idx_codi_template_users (source_id, owner_id),
    FOREIGN KEY (owner_id) REFERENCES users(user_id) ON DELETE CASCADE,
    FOREIGN KEY (academy_id) REFERENCES academies(academy_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
