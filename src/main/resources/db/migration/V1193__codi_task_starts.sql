CREATE TABLE codi_task_starts (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    card_id VARCHAR(64) NOT NULL,
    owner_id BIGINT NOT NULL,
    UNIQUE KEY uq_codi_task_start (card_id, owner_id),
    FOREIGN KEY (owner_id) REFERENCES users(user_id) ON DELETE CASCADE
);
