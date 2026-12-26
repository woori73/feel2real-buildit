-- 포인트 카드 충전(2026-12-26): 같은 카드 결제 기록표를 쓴다. 포인트 결제에는 학원이 없어 business_id가 비고 point_charge_id가 찬다.
SET NAMES utf8mb4;
ALTER TABLE kicc_appcard_payments
  MODIFY business_id BIGINT NULL COMMENT '학원 사업체(easy_businesses.business_id). 포인트 충전이면 NULL',
  ADD COLUMN point_charge_id BIGINT NULL COMMENT '포인트 충전(point_charges.charge_id)',
  ADD INDEX idx_kicc_pay_point_charge (point_charge_id, status);
