-- 코스피200 옵션 콜·풋 표를 장중 5분마다 모은 것(원장 지시 2026-12-29 「만기주 콜풋 결제 흐름」 연구). 표 하나를 CSV gzip으로 둔다. 주문·개인정보 없음.
CREATE TABLE futures_option_boards (
  trade_date DATE NOT NULL,
  taken_at TIME NOT NULL,
  expiry_code VARCHAR(12) NOT NULL,
  expiry_name VARCHAR(12) NOT NULL,
  expiry_date DATE NOT NULL,
  line_count INT NOT NULL,
  csv_gz MEDIUMBLOB NOT NULL,
  PRIMARY KEY (trade_date, taken_at, expiry_code)
);
