-- 원장용 앱 휴대폰 알림(원장 지시 2026-12-24): 학생이 글을 쓰거나 숙제를 알리면 울릴 휴대폰. 내용은 저장하지 않는다.
CREATE TABLE teacher_app_push (
  push_id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  business_id BIGINT NOT NULL,
  endpoint VARCHAR(1000) NOT NULL,
  endpoint_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (push_id),
  UNIQUE KEY uk_teacher_app_push (endpoint_hash, business_id),
  KEY idx_teacher_app_push_business (business_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
