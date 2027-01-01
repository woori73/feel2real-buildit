-- 학생 앱 「채점」과 「확인 시험」: 종이 주간지·변형문제·확인 시험의 문항마다 맞음·틀림·못 풂을 날짜별로 한 번 적는다.
CREATE TABLE student_sheet_marks (
  mark_id     BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  business_id BIGINT       NOT NULL,
  student_id  BIGINT       NOT NULL,
  sheet       VARCHAR(40)  NOT NULL,
  item_id     VARCHAR(50)  NOT NULL,
  subject     VARCHAR(10)  NOT NULL,
  tag         VARCHAR(100) NOT NULL,
  result      VARCHAR(5)   NOT NULL, -- O 맞음, X 틀림, BLANK 못 풂
  marked_on   DATE         NOT NULL, -- 한국 날짜
  marked_at   DATETIME(6)  NOT NULL,
  UNIQUE KEY uk_student_sheet_marks (business_id, student_id, item_id, marked_on)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
