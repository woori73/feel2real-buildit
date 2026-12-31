-- 회원 앱 실증 숫자(원장 지시 2026-12-27 「실증 숫자를 서버에서 수집」). 무엇을 했는지 종류와 시각만 남기고 글·빚 내용은 담지 않는다.
CREATE TABLE codi_member_events (
  event_id   BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id    BIGINT      NOT NULL,
  kind       VARCHAR(20) NOT NULL, -- OPEN, ANSWER_FAIL, SMS_OPEN, FSS_START/SUBMIT/DONE, FUND_START/SUBMIT/DONE
  created_at DATETIME(6) NOT NULL, -- 한국 시간
  KEY idx_codi_member_events_time (created_at),
  KEY idx_codi_member_events_user (user_id, kind, created_at),
  CONSTRAINT fk_codi_member_events_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
