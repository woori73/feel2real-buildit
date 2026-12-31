-- 학생 앱 휴대폰 알림(숙제·복습). 알림 내용은 저장하지 않고 받을 주소와 마지막으로 알린 표시만 둔다.
CREATE TABLE student_codi_push (
  push_id BIGINT NOT NULL AUTO_INCREMENT,
  business_id BIGINT NOT NULL,
  student_id BIGINT NOT NULL,
  endpoint VARCHAR(1000) NOT NULL,
  endpoint_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  homework_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  reminded_on DATE NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (push_id),
  UNIQUE KEY uk_student_codi_push_endpoint (endpoint_hash),
  KEY idx_student_codi_push_student (business_id, student_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 알림을 보내는 서버의 서명 열쇠 1개. 비밀 열쇠는 암호문만 둔다.
CREATE TABLE student_codi_push_key (
  key_id INT NOT NULL,
  public_key VARCHAR(120) NOT NULL,
  private_key_enc VARBINARY(400) NOT NULL,
  PRIMARY KEY (key_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
