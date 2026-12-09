ALTER TABLE easy_ledger_merchant_rules
    ADD COLUMN target VARCHAR(16) NOT NULL DEFAULT 'MERCHANT',
    ADD COLUMN weekday TINYINT NOT NULL DEFAULT 0,
    ADD UNIQUE KEY uk_ledger_rule_condition (business_id, direction, merchant_key, target, weekday);

ALTER TABLE easy_ledger_merchant_rules DROP INDEX uk_easy_ledger_merchant_rule;
