CREATE TABLE codi_memory_choices (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    owner_id BIGINT NOT NULL,
    academy_id BIGINT NOT NULL,
    category VARCHAR(16) NOT NULL,
    enabled BOOLEAN NOT NULL,
    notice_version VARCHAR(30) NULL,
    decided_at DATETIME(6) NOT NULL,
    KEY ix_codi_memory_choice (owner_id, academy_id, category, id),
    FOREIGN KEY (owner_id) REFERENCES users(user_id) ON DELETE CASCADE,
    FOREIGN KEY (academy_id) REFERENCES academies(academy_id) ON DELETE CASCADE
);

CREATE TABLE codi_person_memories (
    id VARCHAR(36) PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    academy_id BIGINT NOT NULL,
    category VARCHAR(16) NOT NULL,
    subject VARCHAR(100) NOT NULL,
    note_enc BLOB NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    KEY ix_codi_memory_person (owner_id, academy_id, category, subject),
    FOREIGN KEY (owner_id) REFERENCES users(user_id) ON DELETE CASCADE,
    FOREIGN KEY (academy_id) REFERENCES academies(academy_id) ON DELETE CASCADE
);
