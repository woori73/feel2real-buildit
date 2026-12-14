ALTER TABLE easy_businesses
    ADD COLUMN billing_account_effective_at DATETIME(6) NULL,
    ADD COLUMN pending_billing_bank_name VARCHAR(40) NULL,
    ADD COLUMN pending_billing_account_no VARCHAR(40) NULL,
    ADD COLUMN pending_billing_account_holder VARCHAR(40) NULL,
    ADD COLUMN pending_billing_effective_at DATETIME(6) NULL;
