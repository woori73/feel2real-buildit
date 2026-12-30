-- SAT·AP 「처음부터」(/testprep/sat/start) 푼 기록. 회원 한 명에 한 줄.
CREATE TABLE tp_start_records (
  user_id    BIGINT      NOT NULL,
  state_json TEXT        NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
