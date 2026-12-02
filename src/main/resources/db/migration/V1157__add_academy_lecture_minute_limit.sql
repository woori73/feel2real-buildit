-- 코디 인강 학원별 월 한도(분). 2026-12-02.
-- nullable: null이면 애플리케이션 설정값(codi.lecture.default-monthly-minute-limit)을 기본 한도로 쓴다.
-- 0 이하로 두면 그 학원은 무제한. F2R 내부 계정(academy_id=0)은 코드에서 항상 무제한.
-- 월별 사용/예약은 기존 codi_usage_counter(confirmed_qty·reserved_qty, task_type='LECTURE_MINUTE')를 쓴다 — 새 테이블 없음.
ALTER TABLE academies ADD COLUMN lecture_minute_limit INT NULL;
