-- 부가세 대상(일반과세) 사업자의 복식장부. 기본은 EXEMPT라 기존 사업체의 분개·숫자는 바뀌지 않는다.
ALTER TABLE `easy_businesses`
    ADD COLUMN `vat_type` VARCHAR(10) NOT NULL DEFAULT 'EXEMPT' COMMENT '부가세 구분: EXEMPT(나누지 않음) | GENERAL(일반과세)',
    ADD COLUMN `vat_from` DATE NULL COMMENT '부가세를 나눠 분개하기 시작하는 날';

ALTER TABLE `easy_transactions`
    ADD COLUMN `ledger_vat` BIGINT NULL COMMENT '장부 분개에서 나눈 부가세(원). NULL은 나누지 않음';

INSERT INTO `easy_accounts` (`code`, `name`, `direction`, `sort_order`, `active`)
    SELECT 'VAT_PAID', '부가세대급금', 'ASSET', 36, TRUE FROM DUAL
    WHERE NOT EXISTS (SELECT 1 FROM `easy_accounts` WHERE `code` = 'VAT_PAID');

INSERT INTO `easy_accounts` (`code`, `name`, `direction`, `sort_order`, `active`)
    SELECT 'VAT_RECEIVED', '부가세예수금', 'LIABILITY', 97, TRUE FROM DUAL
    WHERE NOT EXISTS (SELECT 1 FROM `easy_accounts` WHERE `code` = 'VAT_RECEIVED');
