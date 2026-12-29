-- 하루에 여러 번 거래하는 가상 규칙도 적을 수 있게 순서를 더한다. 지난 기록은 모두 1번째가 된다.
ALTER TABLE futures_paper_records
  ADD COLUMN seq SMALLINT NOT NULL DEFAULT 1 AFTER rule_hash,
  DROP PRIMARY KEY,
  ADD PRIMARY KEY (trade_date, rule_id, rule_hash, seq);
