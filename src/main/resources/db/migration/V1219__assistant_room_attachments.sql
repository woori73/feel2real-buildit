-- 비서방 글 첨부(원장 결정 2026-12-12, 비서실장 4단계): 코디가 로그인하지 못하는 사이트(카드사·은행·여신협회)의 자료를
-- 바깥 비서(피클 등)가 직접 로그인해 내려받은 뒤 비서방 글에 파일로 돌려준다. 로그인 정보는 원장과 그 비서 사이에만 있고
-- F2R은 보지 않는다. 파일은 비공개 저장소(FileStorage.saveRaw)에 두고 내려받기는 방 주인(원장)과 코디 대화 턴만 한다.
-- 형식: xlsx·xls·csv·pdf·jpg·png, 한 파일 10MB, 글 하나에 5개. 서버가 첫 바이트로 형식을 확인하고 실행하지 않는다.
-- 보관: 올린 뒤 30일(expires_at)이 지나면 저장소의 파일을 지우고 storage_key를 비운다(행은 「기간 지남」 표시용으로 남김).
-- 글·방을 지우면 행은 CASCADE로 지워지고 저장소 파일은 서비스가 커밋 뒤 지운다.
CREATE TABLE assistant_room_attachments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  room_id BIGINT NOT NULL,
  post_id BIGINT NOT NULL,
  filename VARCHAR(180) NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  byte_size BIGINT NOT NULL,
  sha256 CHAR(64) NOT NULL,
  storage_key VARCHAR(500) NULL,
  created_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  INDEX idx_assistant_room_attachment_post (post_id, id),
  INDEX idx_assistant_room_attachment_room (room_id),
  INDEX idx_assistant_room_attachment_expiry (expires_at),
  CONSTRAINT fk_assistant_room_attachment_room FOREIGN KEY (room_id) REFERENCES assistant_rooms(id) ON DELETE CASCADE,
  CONSTRAINT fk_assistant_room_attachment_post FOREIGN KEY (post_id) REFERENCES assistant_room_posts(id) ON DELETE CASCADE
);
