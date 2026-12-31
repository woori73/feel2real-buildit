-- 회원용 학생 앱(원장 지시 2026-12-25): 로그인한 회원이 학생 앱을 쓴다. 재원생 학생부와 섞이지 않게 상태를 따로 둔다.
ALTER TABLE easy_students
  MODIFY COLUMN status ENUM('ENROLLED','WITHDRAWN','GRADUATED','MEMBER') NOT NULL DEFAULT 'ENROLLED';

-- 학생 앱 기록은 사업체에 묶인다. 회원은 장부에 보이지 않는(active=FALSE) 이 사업체에 묶는다.
INSERT INTO easy_businesses (code, name, active, sort_order) VALUES ('F2R_MEMBER', '회원 학생', FALSE, 9999);

CREATE TABLE member_students (
  user_id    BIGINT      NOT NULL PRIMARY KEY,
  student_id BIGINT      NOT NULL,
  created_at DATETIME(6) NOT NULL,
  UNIQUE KEY uk_member_students_student (student_id),
  CONSTRAINT fk_member_students_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE,
  CONSTRAINT fk_member_students_student FOREIGN KEY (student_id) REFERENCES easy_students (student_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 코디가 답한 질문 하나에 한 줄. 이번 주(한국 시간 월요일부터) paid=0 줄 수가 쓴 무료 횟수다.
CREATE TABLE member_codi_uses (
  use_id     BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id    BIGINT      NOT NULL,
  week_start DATE        NOT NULL,
  paid       BOOLEAN     NOT NULL,
  created_at DATETIME(6) NOT NULL,
  KEY idx_member_codi_uses_week (user_id, week_start, paid),
  CONSTRAINT fk_member_codi_uses_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 우리 학교 예상문제 의뢰. 포인트를 낸 뒤 한 줄이 생긴다.
CREATE TABLE school_orders (
  order_id       BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id        BIGINT        NOT NULL,
  school         VARCHAR(30)   NOT NULL,
  grade          TINYINT       NOT NULL, -- 1~12 (중1=7, 고1=10)
  subject        VARCHAR(20)   NOT NULL,
  term           VARCHAR(20)   NOT NULL,
  exam_date      DATE          NULL,
  question_count SMALLINT      NOT NULL, -- 40 / 80
  price          INT           NOT NULL,
  range_text     VARCHAR(1000) NOT NULL,
  tips           VARCHAR(2000) NOT NULL,
  status         VARCHAR(10)   NOT NULL, -- PAID 만드는 중 / SENT 보냄 / REFUNDED 포인트 돌려줌
  reply          VARCHAR(200)  NULL,
  created_at     DATETIME(6)   NOT NULL,
  decided_by     BIGINT        NULL,
  decided_at     DATETIME(6)   NULL,
  KEY idx_school_orders_status (status, order_id),
  KEY idx_school_orders_user (user_id, order_id),
  CONSTRAINT fk_school_orders_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE school_order_files (
  file_id    BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_id   BIGINT       NOT NULL,
  kind       VARCHAR(10)  NOT NULL, -- EXAM 기출 / NOTE 필기·프린트 / QUESTION 만든 문제지 / ANSWER 만든 해설지
  file_name  VARCHAR(180) NOT NULL,
  media_type VARCHAR(40)  NOT NULL,
  content    LONGBLOB     NOT NULL,
  KEY idx_school_order_files_order (order_id, kind),
  CONSTRAINT fk_school_order_files_order FOREIGN KEY (order_id) REFERENCES school_orders (order_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 충전할 때 「만 19세 이상이거나 보호자 동의를 받음」을 확인한 기록.
ALTER TABLE point_charges ADD COLUMN guardian_ok BOOLEAN NOT NULL DEFAULT FALSE;

-- 회원 탈퇴는 users 줄을 지운다. 장부는 남기고 연결만 풀어 탈퇴가 막히지 않게 한다.
ALTER TABLE point_entries DROP FOREIGN KEY fk_point_entries_user;
ALTER TABLE point_charges DROP FOREIGN KEY fk_point_charges_user;
ALTER TABLE point_exams DROP FOREIGN KEY fk_point_exams_user;
