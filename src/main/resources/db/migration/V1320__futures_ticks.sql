-- 코스피200 선물의 체결 하나하나(원장 지시 2026-12-29 「초 단위 기록 만들기」). 1분치씩 CSV gzip으로 둔다. 주문·개인정보 없음.
CREATE TABLE futures_ticks (
  trade_date DATE NOT NULL,
  saved_at DATETIME(6) NOT NULL,
  contract VARCHAR(10) NOT NULL,
  first_at TIME NOT NULL,
  last_at TIME NOT NULL,
  line_count INT NOT NULL,
  contracts INT NOT NULL,
  total_volume INT NOT NULL,
  csv_gz MEDIUMBLOB NOT NULL,
  PRIMARY KEY (trade_date, saved_at)
);
