-- 회원 앱에서 대화 말고 코디가 해 준 일(채무 사진 정리, 금감원 민원 글). 대화와 합쳐 하루 무료 횟수로 센다(원장 확정 2026-12-26).
CREATE TABLE codi_member_uses (
  use_id     BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id    BIGINT      NOT NULL,
  kind       VARCHAR(20) NOT NULL, -- DEBT_PHOTO 채무 사진 정리 / FSS_TEXT 금감원 민원 글
  created_at DATETIME(6) NOT NULL,
  KEY idx_codi_member_uses_user_time (user_id, created_at),
  CONSTRAINT fk_codi_member_uses_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
