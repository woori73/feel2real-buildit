ALTER TABLE easy_tuition_bill_links
    ADD COLUMN share_token_enc VARBINARY(256) NULL,
    ADD COLUMN share_until DATETIME(6) NULL,
    ADD INDEX idx_tuition_link_share_until (share_until);
