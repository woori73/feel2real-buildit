ALTER TABLE parent_notice_drafts MODIFY COLUMN body VARCHAR(1000) NOT NULL;

CREATE TABLE parent_notice_links (
    token_hash VARCHAR(64) NOT NULL PRIMARY KEY,
    draft_id VARCHAR(36) NOT NULL,
    academy_name VARCHAR(100) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    INDEX idx_parent_notice_links_draft (draft_id),
    CONSTRAINT fk_parent_notice_links_draft FOREIGN KEY (draft_id) REFERENCES parent_notice_drafts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
