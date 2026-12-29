-- 자동 모의 매매를 하루 여러 번 적는다(볼밴 돌파, 원장 지시 2026-12-29). seq는 그날 그 규칙의 몇 번째 거래인지. 실제 주문은 없다.
ALTER TABLE futures_auto_trades
  ADD COLUMN seq SMALLINT NOT NULL DEFAULT 1,
  DROP PRIMARY KEY,
  ADD PRIMARY KEY (trade_date, rule_id, seq);
