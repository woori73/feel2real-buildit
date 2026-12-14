-- 학원 전용 코디(재원생) 월 비용 상한(원장 확정 2026-12-13: 학원 전체 월 30,000원, 한국 시간 달력 월).
-- 학생이 「내 기록 지우기」를 해도 이번 달 합계가 줄지 않도록 원본(student_codi_events)과 따로 학원·월별 합계를 둔다.
-- 학생 식별 정보 없음. 자동 삭제하지 않는다.
CREATE TABLE student_codi_usage_monthly (
  business_id BIGINT NOT NULL,
  month_start DATE NOT NULL,
  cost_milliwon_total BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (business_id, month_start)
);
