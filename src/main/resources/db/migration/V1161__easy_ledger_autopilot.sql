ALTER TABLE easy_businesses
    ADD COLUMN auto_ledger BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN tax_industry_code VARCHAR(40) NOT NULL DEFAULT 'education',
    ADD COLUMN tax_partner_interest BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE easy_transactions
    ADD COLUMN ledger_question VARCHAR(32) NULL,
    ADD COLUMN ledger_auto_basis VARCHAR(100) NULL,
    ADD COLUMN ledger_account_selected BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN ledger_merchant_key VARCHAR(64) NULL,
    ADD INDEX ix_easy_ledger_questions (business_id, occurred_on, ledger_question),
    ADD INDEX ix_easy_ledger_history (business_id, direction, ledger_merchant_key),
    ADD INDEX ix_easy_ledger_fingerprint (business_id, fingerprint);

ALTER TABLE easy_journal_entries
    ADD COLUMN auto_basis VARCHAR(100) NULL;

CREATE TABLE easy_ledger_merchant_rules (
    rule_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    business_id BIGINT NOT NULL,
    direction VARCHAR(20) NOT NULL,
    merchant_key VARCHAR(64) NOT NULL,
    account_id BIGINT NULL,
    private_use BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_easy_ledger_rule_business FOREIGN KEY (business_id) REFERENCES easy_businesses(business_id),
    CONSTRAINT fk_easy_ledger_rule_account FOREIGN KEY (account_id) REFERENCES easy_accounts(account_id),
    CONSTRAINT uk_easy_ledger_merchant_rule UNIQUE (business_id, direction, merchant_key)
);

CREATE TABLE easy_tax_files (
    file_id VARCHAR(36) NOT NULL PRIMARY KEY,
    business_id BIGINT NOT NULL,
    filename VARCHAR(100) NOT NULL,
    storage_key VARCHAR(500) NOT NULL,
    size_bytes BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_easy_tax_files_business FOREIGN KEY (business_id) REFERENCES easy_businesses(business_id)
);

-- Queue unposted transactions in open fiscal years for every business using automatic ledger review.
UPDATE easy_transactions t
JOIN easy_businesses b ON b.business_id = t.business_id
SET t.ledger_question = CASE WHEN t.account_id IS NULL THEN 'LOW' ELSE 'MEDIUM' END
WHERE b.auto_ledger = TRUE
  AND t.ledger_question IS NULL
  AND t.amount > 0
  AND COALESCE(t.source_kind, '') <> 'EASYSHOP_FUNDS'
  AND NOT (t.direction = 'INCOME' AND COALESCE(t.tax_class, '') = 'NOT_INCOME')
  AND NOT (t.direction = 'EXPENSE' AND COALESCE(t.tax_class, '') = 'NOT_EXPENSE')
  AND NOT EXISTS (
      SELECT 1 FROM easy_annual_closings c
      WHERE c.business_id = t.business_id AND c.fiscal_year = YEAR(t.occurred_on) AND c.status = 'CLOSED'
  )
  AND NOT EXISTS (SELECT 1 FROM easy_journal_entries e WHERE e.txn_id = t.txn_id AND e.status = 'POSTED');
