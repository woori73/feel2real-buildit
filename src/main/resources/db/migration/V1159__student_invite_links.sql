ALTER TABLE users ADD COLUMN codi_student_invite BOOLEAN DEFAULT TRUE;

CREATE TABLE student_invite_batches (
    batch_id CHAR(36) NOT NULL,
    business_id BIGINT NOT NULL,
    assignment_id BIGINT NULL,
    exam_title VARCHAR(255) NULL,
    closes_at DATETIME NULL,
    expires_at DATETIME(6) NOT NULL,
    link_expires_at DATETIME(6) NOT NULL,
    PRIMARY KEY (batch_id),
    INDEX idx_student_invite_expiry (expires_at),
    INDEX idx_student_invite_link_expiry (link_expires_at)
);

CREATE TABLE student_invite_links (
    batch_id CHAR(36) NOT NULL,
    student_id BIGINT NOT NULL,
    masked_name VARCHAR(255) NOT NULL,
    invite_status VARCHAR(20) NOT NULL,
    code_id BIGINT NULL,
    token_hash CHAR(64) NULL,
    encrypted_token VARBINARY(96) NULL,
    PRIMARY KEY (batch_id, student_id),
    UNIQUE KEY uq_student_invite_token_hash (token_hash),
    INDEX idx_student_invite_student (student_id, batch_id),
    CONSTRAINT fk_student_invite_batch FOREIGN KEY (batch_id) REFERENCES student_invite_batches(batch_id)
);
