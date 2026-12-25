-- 교재 답안지. 책 내용은 담지 않고 단원별 문항 번호와 정답만 둔다. 채점 기록(easy_grading_records)과는 잇지 않아서
-- 답안지를 지워도 이미 올라간 채점은 남는다.
CREATE TABLE easy_textbooks (
  textbook_id BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  business_id BIGINT       NOT NULL,
  title       VARCHAR(200) NOT NULL,
  title_key   VARCHAR(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL, -- 띄어쓰기·대소문자를 없앤 제목
  created_by  BIGINT       NOT NULL,
  created_at  DATETIME(6)  NOT NULL,
  updated_at  DATETIME(6)  NOT NULL,
  UNIQUE KEY uk_easy_textbooks_title (business_id, title_key),
  CONSTRAINT fk_easy_textbooks_business FOREIGN KEY (business_id) REFERENCES easy_businesses (business_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE easy_textbook_keys (
  key_id      BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  textbook_id BIGINT       NOT NULL,
  unit        VARCHAR(200) NOT NULL,
  unit_key    VARCHAR(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  answers     MEDIUMTEXT   NOT NULL, -- JSON [{no, answer}]
  updated_by  BIGINT       NOT NULL,
  created_at  DATETIME(6)  NOT NULL,
  updated_at  DATETIME(6)  NOT NULL,
  UNIQUE KEY uk_easy_textbook_keys_unit (textbook_id, unit_key),
  CONSTRAINT fk_easy_textbook_keys_book FOREIGN KEY (textbook_id) REFERENCES easy_textbooks (textbook_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 어느 학생이 어느 교재를 쓰는지.
CREATE TABLE easy_textbook_students (
  textbook_id BIGINT      NOT NULL,
  student_id  BIGINT      NOT NULL,
  created_at  DATETIME(6) NOT NULL,
  PRIMARY KEY (textbook_id, student_id),
  KEY idx_easy_textbook_students_student (student_id),
  CONSTRAINT fk_easy_textbook_students_book FOREIGN KEY (textbook_id) REFERENCES easy_textbooks (textbook_id) ON DELETE CASCADE,
  CONSTRAINT fk_easy_textbook_students_student FOREIGN KEY (student_id) REFERENCES easy_students (student_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
