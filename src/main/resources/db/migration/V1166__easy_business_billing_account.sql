ALTER TABLE easy_businesses
    ADD COLUMN billing_bank_name VARCHAR(40) NULL,
    ADD COLUMN billing_account_no VARCHAR(40) NULL,
    ADD COLUMN billing_account_holder VARCHAR(40) NULL;
