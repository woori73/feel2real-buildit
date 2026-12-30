-- 원장 확정 2026-12-30: 미리 만들어 둔 자료는 1문항 150포인트에서 100포인트로 내린다.
-- 문항 수로 값을 매긴 자료만 바꾸고, 값을 따로 적은 자료(해설지, 워크북 등)는 그대로 둔다. 이미 산 기록은 바뀌지 않는다.
UPDATE point_products SET price = question_count * 100 WHERE question_count > 0 AND price = question_count * 150;
