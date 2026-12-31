-- 회원 포인트(원장 지시 2026-12-25): 1포인트 = 1원. 변형 문제를 받을 때만 쓴다.
-- 잔액은 저장하지 않고 point_entries 합계로 센다. 기록은 고치거나 지우지 않는다.
CREATE TABLE point_entries (
  entry_id   BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id    BIGINT       NOT NULL,
  kind       VARCHAR(12)  NOT NULL, -- CHARGE 충전 / REWARD 기출 제공·친구 초대 / USE 사용 / REFUND 환불
  amount     INT          NOT NULL, -- 들어오면 +, 나가면 -
  ref_key    VARCHAR(80)  NOT NULL, -- 같은 일이 두 번 기록되지 않게 한다
  memo       VARCHAR(200) NOT NULL,
  created_by BIGINT       NOT NULL,
  created_at DATETIME(6)  NOT NULL,
  UNIQUE KEY uk_point_entries_ref (ref_key),
  KEY idx_point_entries_user (user_id, entry_id),
  CONSTRAINT fk_point_entries_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 충전 신청. 입금을 확인하면 DONE이 되고 그만큼 point_entries에 들어간다.
CREATE TABLE point_charges (
  charge_id  BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id    BIGINT      NOT NULL,
  amount     INT         NOT NULL,
  depositor  VARCHAR(30) NOT NULL,
  status     VARCHAR(10) NOT NULL, -- WAITING / DONE / CANCELED
  created_at DATETIME(6) NOT NULL,
  decided_by BIGINT      NULL,
  decided_at DATETIME(6) NULL,
  KEY idx_point_charges_status (status, charge_id),
  KEY idx_point_charges_user (user_id, charge_id),
  CONSTRAINT fk_point_charges_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 회원이 올린 학교 기출. 관리자가 확인하면 포인트를 준다. 파일은 관리자만 연다.
CREATE TABLE point_exams (
  exam_id    BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id    BIGINT       NOT NULL,
  school     VARCHAR(30)  NOT NULL,
  exam_year  SMALLINT     NOT NULL,
  grade      TINYINT      NOT NULL,
  subject    VARCHAR(20)  NOT NULL,
  term       VARCHAR(20)  NOT NULL,
  status     VARCHAR(10)  NOT NULL, -- WAITING / DONE / REJECTED
  reply      VARCHAR(200) NULL,
  created_at DATETIME(6)  NOT NULL,
  decided_by BIGINT       NULL,
  decided_at DATETIME(6)  NULL,
  KEY idx_point_exams_status (status, exam_id),
  KEY idx_point_exams_user (user_id, exam_id),
  CONSTRAINT fk_point_exams_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE point_exam_files (
  file_id    BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  exam_id    BIGINT       NOT NULL,
  file_name  VARCHAR(180) NOT NULL,
  media_type VARCHAR(40)  NOT NULL,
  sha256     CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  content    LONGBLOB     NOT NULL,
  KEY idx_point_exam_files_hash (sha256),
  CONSTRAINT fk_point_exam_files FOREIGN KEY (exam_id) REFERENCES point_exams (exam_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 포인트로 받는 변형 문제 PDF. 관리자가 공개로 바꾸기 전에는 회원에게 보이지 않는다.
CREATE TABLE point_products (
  product_id     BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  title          VARCHAR(100) NOT NULL,
  question_count INT          NOT NULL,
  price          INT          NOT NULL,
  content        LONGBLOB     NOT NULL,
  visible        BOOLEAN      NOT NULL,
  created_by     BIGINT       NOT NULL,
  created_at     DATETIME(6)  NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
