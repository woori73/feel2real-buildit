-- 고정 지출(정기 예정 거래) — 원장 지시 2026-12-10.
-- 월세처럼 매달 같은 날 나가는 지출을 등록해 두고, 실제 거래가 들어오기 전에는 「예정」으로만 보여 준다(손익 제외).
-- 수집된 은행 거래가 금액·날짜(±3일)·적요 단서로 맞으면 그 고정 지출과 짝지어 한 번만 분개한다.
CREATE TABLE easy_fixed_expenses (
    fixed_expense_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    business_id BIGINT NOT NULL,
    name VARCHAR(60) NOT NULL,
    account_id BIGINT NOT NULL,
    amount BIGINT NOT NULL,
    day_of_month TINYINT NOT NULL,
    match_hint VARCHAR(100) NULL,
    start_month CHAR(7) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_easy_fixed_expense_business FOREIGN KEY (business_id) REFERENCES easy_businesses(business_id),
    CONSTRAINT fk_easy_fixed_expense_account FOREIGN KEY (account_id) REFERENCES easy_accounts(account_id),
    CONSTRAINT ck_easy_fixed_expense_amount CHECK (amount > 0),
    CONSTRAINT ck_easy_fixed_expense_day CHECK (day_of_month BETWEEN 1 AND 31),
    INDEX idx_easy_fixed_expense_business (business_id)
);

-- 오늘보다 미래 날짜의 지출은 「예정」으로 저장하고 분개하지 않는다(그날이 되면 분개).
-- 고정 지출을 지워도 이미 짝지어진 거래·분개는 남기고 연결만 끊는다(ON DELETE SET NULL).
ALTER TABLE easy_transactions
    ADD COLUMN ledger_scheduled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN fixed_expense_id BIGINT NULL,
    ADD CONSTRAINT fk_easy_txn_fixed_expense FOREIGN KEY (fixed_expense_id)
        REFERENCES easy_fixed_expenses(fixed_expense_id) ON DELETE SET NULL,
    ADD INDEX idx_easy_txn_scheduled (ledger_scheduled, occurred_on);
