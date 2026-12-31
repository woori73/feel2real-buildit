-- 원장이 초대한 선생님과 그 권한(원장 지시 2026-12-26). 출결·수납은 처음에 꺼져 있고 원장이 켠다. 장부 권한은 만들지 않는다(원장만).
CREATE TABLE academy_staff (
  staff_id       BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  business_id    BIGINT      NOT NULL,
  user_id        BIGINT      NULL,             -- 초대를 받은 계정. 받기 전에는 비어 있다
  name           VARCHAR(30) NOT NULL,         -- 원장이 적은 이름
  token_hash     CHAR(64)    NOT NULL,         -- 초대 링크 원문의 SHA-256(원문은 저장하지 않음)
  status         VARCHAR(10) NOT NULL,         -- INVITED 초대함 / ACTIVE 함께 씀 / ENDED 끊음
  can_attendance BOOLEAN     NOT NULL DEFAULT FALSE,
  can_tuition    BOOLEAN     NOT NULL DEFAULT FALSE,
  invited_by     BIGINT      NOT NULL,
  invited_at     DATETIME(6) NOT NULL,
  joined_at      DATETIME(6) NULL,
  ended_at       DATETIME(6) NULL,
  UNIQUE KEY uk_academy_staff_token (token_hash),
  KEY idx_academy_staff_business (business_id, status),
  KEY idx_academy_staff_user (user_id, status),
  CONSTRAINT fk_academy_staff_business FOREIGN KEY (business_id) REFERENCES easy_businesses (business_id),
  CONSTRAINT fk_academy_staff_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
