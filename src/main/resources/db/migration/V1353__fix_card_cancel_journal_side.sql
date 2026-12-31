-- 카드 취소(원거래와 같은 방향으로 저장된 역분개)가 원거래를 줄이지 않고 더해진 분개의 차변·대변을 바로잡는다.
-- 금액·거래·분개 건수는 그대로다. 결산을 마친(CLOSED) 연도와 무효(VOID) 분개는 건드리지 않는다.
CREATE TEMPORARY TABLE tmp_card_cancel_lines AS
SELECT l.line_id, l.debit AS old_debit, l.credit AS old_credit
FROM easy_journal_lines l
JOIN easy_journal_entries e ON e.entry_id = l.entry_id AND e.status = 'POSTED'
JOIN easy_transactions t ON t.txn_id = e.txn_id AND t.is_expense_reversal = 1
JOIN easy_accounts a ON a.account_id = t.account_id AND a.direction = t.direction
WHERE NOT EXISTS (
  SELECT 1 FROM easy_annual_closings c
  WHERE c.business_id = t.business_id AND c.fiscal_year = YEAR(e.occurred_on) AND c.status = 'CLOSED');

UPDATE easy_journal_lines l
JOIN tmp_card_cancel_lines o ON o.line_id = l.line_id
SET l.debit = o.old_credit, l.credit = o.old_debit;

DROP TEMPORARY TABLE tmp_card_cancel_lines;
