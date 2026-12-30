-- 원장 앱 「광고 영상 만들기」(원장 2026-12-30): 요청 한 줄, 대본·장면(JSON), 만든 영상의 보관 주소.
CREATE TABLE ad_reels (
  reel_id     BIGINT        NOT NULL AUTO_INCREMENT,
  user_id     BIGINT        NOT NULL,
  request_id  VARCHAR(64)   NOT NULL,
  ask         VARCHAR(1000) NOT NULL,
  spec_json   TEXT          NULL,
  status      VARCHAR(12)   NOT NULL,
  paid        BOOLEAN       NOT NULL DEFAULT FALSE,
  pay_no      INT           NOT NULL DEFAULT 0,
  video_key   VARCHAR(500)  NULL,
  made_at     DATETIME(6)   NULL,
  edited_at   DATETIME(6)   NULL,
  claimed_at  DATETIME(6)   NULL,
  created_at  DATETIME(6)   NOT NULL,
  PRIMARY KEY (reel_id),
  UNIQUE KEY uk_ad_reels_request (user_id, request_id),
  KEY idx_ad_reels_status (status),
  CONSTRAINT fk_ad_reels_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
