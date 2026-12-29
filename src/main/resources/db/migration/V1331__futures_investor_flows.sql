-- 외국인·기관·개인의 코스피200 선물·콜·풋 매매 누계를 장중 1분마다 모은 것(원장 지시 2026-12-29 「기관별 수집 만들기」). 한 시각의 일곱 상품을 CSV gzip 하나로 둔다. 주문·개인정보 없음.
CREATE TABLE futures_investor_flows (
  trade_date DATE NOT NULL,
  taken_at TIME NOT NULL,
  line_count INT NOT NULL,
  csv_gz BLOB NOT NULL,
  PRIMARY KEY (trade_date, taken_at)
);
