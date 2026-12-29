-- 일부를 쓴 카드 충전의 환불 부탁(2026-12-29). 연락받을 번호만 두고, 처리하면 지운다. 취소를 카드 회사에 묻는 동안의 상태는 CANCELING.
SET NAMES utf8mb4;
ALTER TABLE point_charges ADD COLUMN refund_contact VARCHAR(20) NULL COMMENT '환불 부탁 때 받은 연락처. 처리하면 NULL';
