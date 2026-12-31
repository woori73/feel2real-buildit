-- 원장 앱 「홈페이지 만들기」(원장 2026-12-31): 말로 시킨 일 한 건이 한 행. 고치기 전 내용을 두어 되돌린다.
CREATE TABLE homepage_jobs (
  job_id      BIGINT        NOT NULL AUTO_INCREMENT,
  user_id     BIGINT        NOT NULL,
  request_id  VARCHAR(64)   NOT NULL,
  kind        VARCHAR(8)    NOT NULL,
  ask         VARCHAR(2000) NOT NULL,
  price       INT           NOT NULL,
  status      VARCHAR(8)    NOT NULL,
  note        VARCHAR(300)  NULL,
  before_json MEDIUMTEXT    NULL,
  created_at  DATETIME(6)   NOT NULL,
  PRIMARY KEY (job_id),
  UNIQUE KEY uk_homepage_jobs_request (user_id, request_id),
  CONSTRAINT fk_homepage_jobs_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 홈페이지에 쓰는 수업 사진. 화면에는 token만 나가고 보관 주소는 나가지 않는다.
CREATE TABLE homepage_photos (
  photo_id    BIGINT        NOT NULL AUTO_INCREMENT,
  user_id     BIGINT        NOT NULL,
  token       CHAR(32)      NOT NULL,
  storage_key VARCHAR(500)  NOT NULL,
  removed     BOOLEAN       NOT NULL DEFAULT FALSE,
  created_at  DATETIME(6)   NOT NULL,
  PRIMARY KEY (photo_id),
  UNIQUE KEY uk_homepage_photos_token (token),
  KEY idx_homepage_photos_user (user_id),
  CONSTRAINT fk_homepage_photos_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
