-- 출판사 수입 항목 「교재제작」(원장 확정 2026-12-24). 더하기만 한다: 기존 거래·분개는 바꾸지 않는다.
INSERT INTO easy_accounts (code, name, direction, sort_order, active)
SELECT 'INCOME_BOOK_PRODUCTION', '교재제작', 'INCOME', 3, TRUE
WHERE NOT EXISTS (SELECT 1 FROM easy_accounts WHERE code = 'INCOME_BOOK_PRODUCTION');

UPDATE easy_accounts SET sort_order = 4 WHERE code = 'INCOME_OTHER' AND sort_order = 3;
