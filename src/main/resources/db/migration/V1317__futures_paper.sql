-- 지수선물 하루치 시세 CSV의 보관본. 서버 파일이 사라져도 남게 한다(원장 승인 2026-12-29 「1단계 만들기」).
CREATE TABLE futures_daily_data (
  trade_date DATE NOT NULL,
  kind VARCHAR(8) NOT NULL,
  contract VARCHAR(10) NOT NULL,
  row_count INT NOT NULL,
  csv MEDIUMTEXT NOT NULL,
  saved_at DATETIME(6) NOT NULL,
  PRIMARY KEY (trade_date, kind)
);

-- 고정한 규칙의 가상 매매 기록. 하루·규칙마다 한 줄이고 고치지 않는다. side 0은 신호 없음.
CREATE TABLE futures_paper_records (
  trade_date DATE NOT NULL,
  rule_id VARCHAR(40) NOT NULL,
  rule_hash CHAR(16) NOT NULL,
  rule_name VARCHAR(80) NOT NULL,
  rule_json VARCHAR(1000) NOT NULL,
  side TINYINT NOT NULL,
  entry_at TIME NULL,
  entry_price DECIMAL(8,2) NULL,
  exit_at TIME NULL,
  exit_price DECIMAL(8,2) NULL,
  reason VARCHAR(20) NOT NULL,
  points DECIMAL(8,2) NOT NULL,
  book_points DECIMAL(8,2) NULL,
  recorded_at DATETIME(6) NOT NULL,
  PRIMARY KEY (trade_date, rule_id, rule_hash)
);
