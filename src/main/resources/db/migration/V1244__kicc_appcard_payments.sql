-- ============================================================
-- V1244: KICC 앱카드 단독형 결제 기록 (운영 전 준비, 스위치 kicc.enabled 기본 OFF)
--   설명: 비공개 결제 모듈 문서(docs/KICC_APPCARD.md)
--   · additive only: 새 테이블 1개. 기존 테이블·행 변경 없음.
--   · 카드번호는 KICC가 가려서 준 값(masked_card_no)만 둔다. 카드 비밀번호·유효기간 컬럼 없음.
--   · 수납·청구 링크가 지워져도 돈 기록은 남도록 SET NULL(학원 business_id는 그대로 남는다).
--   · shop_transaction_id UNIQUE = 같은 주문을 두 번 만들지 않는 장치. 승인·취소 거래번호는 여기에 A/C를 붙여 만든다.
-- ============================================================

SET NAMES utf8mb4;
SET CHARACTER SET utf8mb4;

CREATE TABLE `kicc_appcard_payments` (
    `kicc_payment_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `business_id` BIGINT NOT NULL COMMENT '학원 사업체(easy_businesses.business_id)',
    `payment_id` BIGINT NULL COMMENT '결제한 수강료 청구(easy_tuition_payments)',
    `link_id` BIGINT NULL COMMENT '학부모가 연 청구 링크(easy_tuition_bill_links)',
    `shop_transaction_id` VARCHAR(60) NOT NULL COMMENT '가맹점 거래번호 = 주문번호(서버 생성, 추측 불가)',
    `amount` BIGINT NOT NULL COMMENT '주문 시점의 서버 청구 잔액',
    `method` VARCHAR(20) NOT NULL COMMENT 'APPCARD / KAKAOPAY',
    `card_code` VARCHAR(3) NOT NULL COMMENT 'KICC 카드사 코드(카카오페이 KKO)',
    `installment_months` INT NOT NULL DEFAULT 0 COMMENT '0 = 일시불',
    `status` VARCHAR(20) NOT NULL COMMENT 'REQUESTED / CERTIFIED / APPROVED / CANCELED / FAILED',
    `cert_control_no` VARCHAR(40) NULL COMMENT 'KICC 인증 거래번호',
    `approval_req_date` VARCHAR(8) NULL COMMENT '승인 요청일 yyyyMMdd(취소·조회에 필요)',
    `control_no` VARCHAR(20) NULL COMMENT 'KICC 승인 거래번호(취소에 필요)',
    `approval_no` VARCHAR(32) NULL COMMENT '카드 승인번호',
    `approved_amount` BIGINT NULL COMMENT 'KICC가 알려 준 승인 금액',
    `masked_card_no` VARCHAR(20) NULL COMMENT 'KICC가 가린 카드번호(원문 아님)',
    `issuer_code` VARCHAR(3) NULL,
    `easy_pay_provider` VARCHAR(20) NULL COMMENT '간편결제사(KAKAOPAY 등)',
    `cancel_req_date` VARCHAR(8) NULL,
    `cancel_control_no` VARCHAR(20) NULL COMMENT 'KICC 취소 거래번호',
    `failure_code` VARCHAR(40) NULL COMMENT '실패·확인 필요 사유(예: AMOUNT_MISMATCH, RESULT_UNKNOWN, *_CANCEL_FAILED)',
    `failure_message` VARCHAR(200) NULL,
    `requested_at` DATETIME NOT NULL,
    `certified_at` DATETIME NULL,
    `approved_at` DATETIME NULL,
    `canceled_at` DATETIME NULL,
    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    `updated_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `created_by` VARCHAR(50),
    `updated_by` VARCHAR(50),
    CONSTRAINT `fk_kicc_pay_payment` FOREIGN KEY (`payment_id`)
        REFERENCES `easy_tuition_payments` (`payment_id`) ON DELETE SET NULL,
    CONSTRAINT `fk_kicc_pay_link` FOREIGN KEY (`link_id`)
        REFERENCES `easy_tuition_bill_links` (`link_id`) ON DELETE SET NULL,
    CONSTRAINT `chk_kicc_pay_amount` CHECK (`amount` > 0),
    UNIQUE KEY `uk_kicc_pay_shop_txn` (`shop_transaction_id`),
    INDEX `idx_kicc_pay_business` (`business_id`, `kicc_payment_id`),
    INDEX `idx_kicc_pay_payment_status` (`payment_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
