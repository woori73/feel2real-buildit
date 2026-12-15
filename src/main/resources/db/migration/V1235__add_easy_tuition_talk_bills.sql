-- 카톡 결제 청구(1단계: 가짜 연결). docs/easy/payment/TUITION_PAYMENT_DESIGN.md §7.
-- 학부모 전화번호 전체는 저장하지 않는다(끝 4자리만). 수납이 지워지면 같이 지워진다(CASCADE).
CREATE TABLE `easy_tuition_talk_bills` (
    `talk_bill_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `payment_id` BIGINT NOT NULL,
    `provider` VARCHAR(20) NOT NULL COMMENT '보낸 연결 코드 (FAKE = 시험, 돈이 움직이지 않음)',
    `order_id` VARCHAR(40) NOT NULL COMMENT '서버가 만든 주문번호(추측 불가)',
    `amount` BIGINT NOT NULL COMMENT '보낼 때의 서버 청구 잔액',
    `phone_last4` CHAR(4) NOT NULL COMMENT '받는 번호 끝 4자리(전체 번호는 저장하지 않음)',
    `status` VARCHAR(20) NOT NULL COMMENT 'SENT / FAILED / PAID',
    `external_id` VARCHAR(200) NULL COMMENT '연결 회사가 준 청구·결제 식별값(카드정보 아님)',
    `failure_code` VARCHAR(60) NULL,
    `sent_at` DATETIME NULL,
    `paid_at` DATETIME NULL,
    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    `updated_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `created_by` VARCHAR(50),
    `updated_by` VARCHAR(50),
    CONSTRAINT `fk_easy_talk_bill_payment` FOREIGN KEY (`payment_id`)
        REFERENCES `easy_tuition_payments` (`payment_id`) ON DELETE CASCADE,
    CONSTRAINT `chk_easy_talk_bill_amount` CHECK (`amount` > 0),
    UNIQUE KEY `uk_easy_talk_bill_order_id` (`order_id`),
    INDEX `idx_easy_talk_bill_payment` (`payment_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
