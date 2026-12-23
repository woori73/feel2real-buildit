-- 지문 하나로 만든 해설서·워크북·기출예상문제지. 고칠 때마다 새 줄로 쌓아 이전 판도 다시 열 수 있다.
CREATE TABLE study_packs (
  pack_id       CHAR(36)     NOT NULL PRIMARY KEY,
  academy_id    BIGINT       NOT NULL,
  user_id       BIGINT       NOT NULL,
  subject       VARCHAR(20)  NOT NULL,
  title         VARCHAR(200) NOT NULL,
  school        VARCHAR(100) NULL,
  input_hash    CHAR(64)     NOT NULL,
  input_json    MEDIUMTEXT   NOT NULL,
  guide_html    MEDIUMTEXT   NOT NULL,
  workbook_html MEDIUMTEXT   NULL,
  previous_id   CHAR(36)     NULL,
  created_at    DATETIME(6)  NOT NULL,
  UNIQUE KEY uk_study_packs_input (academy_id, input_hash),
  KEY idx_study_packs_recent (academy_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
