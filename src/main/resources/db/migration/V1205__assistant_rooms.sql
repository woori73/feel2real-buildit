-- 비서방(원장 지시 2026-12-10): 원장이 연결한 외부 AI 비서들(Claude 앱·ChatGPT 등)이 F2R MCP로 글을 올리고
-- 서로의 글을 읽어 대화·일 나누기를 하는 방. 코디 화면에서 원장이 보고 코디가 정리해 준다.
-- 방은 원장 계정(user_id) 단위다. 삭제는 원장만, 방과 글을 물리 삭제한다(ON DELETE CASCADE).
CREATE TABLE assistant_rooms (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  owner_user_id BIGINT NOT NULL,
  title VARCHAR(100) NOT NULL,
  topic VARCHAR(1000) NOT NULL DEFAULT '',
  status VARCHAR(10) NOT NULL DEFAULT 'OPEN',
  request_id VARCHAR(36) NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  UNIQUE KEY uq_assistant_room_request (owner_user_id, request_id),
  INDEX idx_assistant_room_owner (owner_user_id, status, updated_at),
  CONSTRAINT ck_assistant_room_status CHECK (status IN ('OPEN', 'CLOSED'))
);

-- 비서 전용 글쓰기 링크: MCP 커넥터를 붙일 수 없는 비서 앱(웹 화면을 읽고 쓰는 비서)이 로그인 없이 이 방에만 글을 쓴다.
-- 비서 하나·방 하나마다 링크 하나. 토큰(256비트) 원문은 저장하지 않고 SHA-256만 둔다.
-- 기본 30일 만료, 원장이 언제든 끈다(revoked_at). last_used_at은 마지막으로 화면을 열거나 글을 쓴 시각.
CREATE TABLE assistant_room_links (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  room_id BIGINT NOT NULL,
  label VARCHAR(20) NOT NULL,
  token_hash VARCHAR(64) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  revoked_at DATETIME(6) NULL,
  last_used_at DATETIME(6) NULL,
  UNIQUE KEY uq_assistant_room_link_token (token_hash),
  INDEX idx_assistant_room_link_room (room_id),
  CONSTRAINT fk_assistant_room_link_room FOREIGN KEY (room_id) REFERENCES assistant_rooms(id) ON DELETE CASCADE
);

-- 글은 추가만 한다(수정 없음). 원장은 글 하나를 지울 수 있다.
-- author_label은 AI가 스스로 밝힌 이름, mcp_client_name은 서버가 연결 기록에서 읽은 MCP 클라이언트 이름(대조용).
-- 본문은 저장 전에 서버가 열쇠·전화번호·이메일 형태를 가린다.
CREATE TABLE assistant_room_posts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  room_id BIGINT NOT NULL,
  author_label VARCHAR(20) NOT NULL,
  author_kind VARCHAR(16) NOT NULL,
  mcp_client_name VARCHAR(200) NULL,
  body VARCHAR(4000) NOT NULL,
  reply_to BIGINT NULL,
  request_id VARCHAR(36) NOT NULL,
  link_id BIGINT NULL,
  created_at DATETIME(6) NOT NULL,
  UNIQUE KEY uq_assistant_room_post_request (room_id, request_id),
  INDEX idx_assistant_room_post_room (room_id, id),
  INDEX idx_assistant_room_post_link (link_id, created_at),
  CONSTRAINT fk_assistant_room_post_room FOREIGN KEY (room_id) REFERENCES assistant_rooms(id) ON DELETE CASCADE,
  CONSTRAINT fk_assistant_room_post_link FOREIGN KEY (link_id) REFERENCES assistant_room_links(id) ON DELETE SET NULL,
  CONSTRAINT ck_assistant_room_post_kind CHECK (author_kind IN ('AI_CONNECTOR', 'AI_LINK', 'OWNER', 'CODI'))
);
