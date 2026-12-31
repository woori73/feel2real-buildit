-- 「코디와 연습」: 원장·강사가 학생에게 보낸 문제 묶음. 거두면 줄을 지우고, 학생이 푼 기록(student_practice_tries)은 남는다.
CREATE TABLE student_practice_opens (
  business_id BIGINT       NOT NULL,
  student_id  BIGINT       NOT NULL,
  unit        VARCHAR(100) NOT NULL, -- 묶음 이름(예: 영어 지문 어법, 공통수학1 Ⅰ. 다항식)
  opened_by   BIGINT       NOT NULL,
  opened_at   DATETIME(6)  NOT NULL,
  PRIMARY KEY (business_id, student_id, unit)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
