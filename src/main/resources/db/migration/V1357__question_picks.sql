-- 변형문제 골라 받기(원장 확정 2026-12-31): 교재 → 강 → 지문 → 유형을 골라 고른 문항만 포인트로 받는다.
CREATE TABLE question_units (
  unit_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  grade TINYINT NOT NULL,
  book VARCHAR(80) NOT NULL,
  unit_no SMALLINT NOT NULL,
  price INT NOT NULL DEFAULT 100,
  pdf LONGBLOB NOT NULL,
  visible BOOLEAN NOT NULL DEFAULT FALSE,
  created_by BIGINT NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  UNIQUE KEY uk_question_units_book (book, unit_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE question_items (
  item_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  unit_id BIGINT NOT NULL,
  passage SMALLINT NOT NULL,
  type VARCHAR(20) NOT NULL,
  page_no SMALLINT NOT NULL,
  UNIQUE KEY uk_question_items_type (unit_id, passage, type),
  CONSTRAINT fk_question_items_unit FOREIGN KEY (unit_id) REFERENCES question_units (unit_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE question_owned (
  user_id BIGINT NOT NULL,
  item_id BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (user_id, item_id),
  CONSTRAINT fk_question_owned_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE,
  CONSTRAINT fk_question_owned_item FOREIGN KEY (item_id) REFERENCES question_items (item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
