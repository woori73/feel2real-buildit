-- 원장 앱 광고 영상을 원장의 인스타그램에 올리기(원장 2026-12-31): 원장별 연결(토큰은 암호화해서만)과 올린 기록.
CREATE TABLE instagram_links (
  user_id      BIGINT       NOT NULL,
  ig_user_id   VARCHAR(64)  NOT NULL,
  username     VARCHAR(100) NOT NULL,
  token_enc    TEXT         NOT NULL,
  expires_at   DATETIME(6)  NOT NULL,
  refreshed_at DATETIME(6)  NOT NULL,
  PRIMARY KEY (user_id),
  CONSTRAINT fk_instagram_links_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE ad_reel_posts (
  post_id      BIGINT        NOT NULL AUTO_INCREMENT,
  reel_id      BIGINT        NOT NULL,
  token        VARCHAR(64)   NOT NULL,
  caption      TEXT          NOT NULL,
  status       VARCHAR(12)   NOT NULL,
  container_id VARCHAR(64)   NULL,
  link         VARCHAR(500)  NULL,
  reason       VARCHAR(300)  NULL,
  claimed_at   DATETIME(6)   NOT NULL,
  created_at   DATETIME(6)   NOT NULL,
  PRIMARY KEY (post_id),
  UNIQUE KEY uk_ad_reel_posts_token (token),
  KEY idx_ad_reel_posts_reel (reel_id),
  KEY idx_ad_reel_posts_status (status),
  CONSTRAINT fk_ad_reel_posts_reel FOREIGN KEY (reel_id) REFERENCES ad_reels (reel_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
