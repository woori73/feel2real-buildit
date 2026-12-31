-- 학생 앱 「선생님과 이야기」: 학원(원장용 앱)과 학생 한 명이 주고받는 글(원장 지시 2026-12-24).
CREATE TABLE student_codi_messages (
  message_id BIGINT NOT NULL AUTO_INCREMENT,
  business_id BIGINT NOT NULL,
  student_id BIGINT NOT NULL,
  from_academy TINYINT(1) NOT NULL,
  body VARCHAR(1000) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  read_at DATETIME(6) NULL,
  notified_at DATETIME(6) NULL,
  PRIMARY KEY (message_id),
  KEY idx_student_codi_messages_student (business_id, student_id, message_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
