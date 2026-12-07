CREATE TABLE codi_memory_preferences (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, room_id VARCHAR(36) NOT NULL, category VARCHAR(20) NOT NULL,
 enabled BOOLEAN NOT NULL, owner_id BIGINT NOT NULL, changed_at TIMESTAMP(6) NOT NULL,
 notice_version VARCHAR(32) NOT NULL, INDEX ix_codi_memory_pref(room_id, category, id),
 FOREIGN KEY (room_id) REFERENCES codi_agent_rooms(id)
);
ALTER TABLE codi_agent_turns ADD memory_category VARCHAR(64) NULL,
 ADD private_memory MEDIUMBLOB NULL, ADD INDEX ix_codi_memory_turn(room_id,memory_category,id);
