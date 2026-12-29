-- 아침 자동 모의 매매 기록(원장 지시 2026-12-29). 하루·규칙마다 한 줄. side 0은 들어가지 않은 날. 실제 주문은 없다.
CREATE TABLE futures_auto_trades (
  trade_date DATE NOT NULL,
  rule_id VARCHAR(40) NOT NULL,
  contract VARCHAR(10) NOT NULL,
  side TINYINT NOT NULL,
  entry_at TIME NULL,
  entry_price DECIMAL(8,2) NULL,
  delay_seconds INT NULL,
  exit_at TIME NULL,
  exit_price DECIMAL(8,2) NULL,
  reason VARCHAR(30) NOT NULL,
  points DECIMAL(8,2) NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (trade_date, rule_id)
);
