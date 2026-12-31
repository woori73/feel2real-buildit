-- 위메이드방 「최근 소식」: 연결된 AI 비서가 초안을 올리고 관리자가 화면에서 올리기를 눌러야 보인다(원장 2026-12-22).
CREATE TABLE wemade_recent_notes (
  id BIGINT NOT NULL AUTO_INCREMENT,
  author_label VARCHAR(40) NOT NULL,
  title VARCHAR(120) NOT NULL,
  body VARCHAR(3000) NOT NULL,
  source_url VARCHAR(500) NULL,
  status VARCHAR(12) NOT NULL,
  content_hash CHAR(64) NOT NULL,
  created_by_user_id BIGINT NOT NULL,
  published_at DATETIME(6) NULL,
  created_at DATETIME(6) NULL,
  updated_at DATETIME(6) NULL,
  created_by VARCHAR(50) NULL,
  updated_by VARCHAR(50) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_wemade_recent_notes_hash (content_hash),
  KEY idx_wemade_recent_notes_status (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
