-- 회원이 스스로 남긴 감면율 결과(원장 승인 2026-12-28). 누가 남겼는지는 담지 않는다. entry_key는 그 휴대폰만 아는 번호로, 본인이 고치거나 지울 때 쓴다.
CREATE TABLE member_rate_results (
  id            BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  entry_key     CHAR(36)    NOT NULL,
  kind          VARCHAR(5)  NOT NULL, -- FINAL 확정안, TEMP 임시안
  rate          INT         NOT NULL, -- 감면율 0~100(%)
  applied_month CHAR(7)     NULL,     -- 신청한 달 YYYY-MM
  debt          INT         NOT NULL, -- 아래 금액은 모두 만원
  income        INT         NOT NULL,
  family        INT         NOT NULL,
  weak          BOOLEAN     NOT NULL,
  region        VARCHAR(5)  NOT NULL, -- seoul, metro, city, etc
  asset         INT         NOT NULL,
  updated_on    DATE        NOT NULL,
  UNIQUE KEY uk_member_rate_results_key (entry_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
