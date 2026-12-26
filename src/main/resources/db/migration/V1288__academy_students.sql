-- 학원 초대 링크로 연결된 회원 학생(원장 지시 2026-12-26). 학생이 신청하고 원장이 받아야 연결된다.
-- 연결된 뒤 기록은 그 학원 학생부의 student_id에 쌓인다. 연결 전 기록은 회원 자리(member_students)에 남아 학원에서 읽을 수 없다.
CREATE TABLE academy_join_codes (
  business_id BIGINT      NOT NULL PRIMARY KEY,
  code        VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL, -- 단체방에 올려도 되는 링크(원장이 받아야 연결되므로 비밀이 아니다)
  created_at  DATETIME(6) NOT NULL,
  UNIQUE KEY uk_academy_join_codes_code (code),
  CONSTRAINT fk_academy_join_codes_business FOREIGN KEY (business_id) REFERENCES easy_businesses (business_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE academy_student_links (
  link_id      BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  business_id  BIGINT      NOT NULL,
  user_id      BIGINT      NOT NULL,
  student_id   BIGINT      NULL,             -- 받은 뒤 그 학원 학생부의 학생
  status       VARCHAR(10) NOT NULL,         -- REQUESTED 신청 / ACTIVE 연결됨 / ENDED 끊음·받지 않음
  requested_at DATETIME(6) NOT NULL,
  joined_at    DATETIME(6) NULL,
  ended_at     DATETIME(6) NULL,
  KEY idx_academy_student_links_business (business_id, status),
  KEY idx_academy_student_links_user (user_id, status),
  KEY idx_academy_student_links_student (student_id, status),
  CONSTRAINT fk_academy_student_links_business FOREIGN KEY (business_id) REFERENCES easy_businesses (business_id),
  CONSTRAINT fk_academy_student_links_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE,
  CONSTRAINT fk_academy_student_links_student FOREIGN KEY (student_id) REFERENCES easy_students (student_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
