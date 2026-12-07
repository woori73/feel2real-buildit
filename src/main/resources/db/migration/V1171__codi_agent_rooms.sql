INSERT INTO mcp_clients(id,name,redirect_uris) VALUES ('f2r-codi-agent','코디 앱','[]');
CREATE TABLE codi_agent_rooms (
 id VARCHAR(36) PRIMARY KEY, owner_id BIGINT NOT NULL, academy_id BIGINT NOT NULL,
 inflight_id VARCHAR(36), inflight_until TIMESTAMP(6) NULL,
 grant_id VARCHAR(64), UNIQUE KEY uq_codi_agent_owner(owner_id,academy_id)
);
CREATE TABLE codi_agent_turns (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, room_id VARCHAR(36) NOT NULL, request_id VARCHAR(36) NOT NULL,
 question MEDIUMTEXT NOT NULL, reply MEDIUMTEXT NOT NULL, model VARCHAR(100),
 decisions MEDIUMTEXT NOT NULL, created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 UNIQUE KEY uq_codi_turn(room_id,request_id), FOREIGN KEY(room_id) REFERENCES codi_agent_rooms(id)
);
