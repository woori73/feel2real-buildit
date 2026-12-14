-- 코디 비서 칸 5개 → 10개(원장 실사용 2026-12-11): 비서 설정에 등록할 수 있는 외부 AI 비서를 10개까지 늘린다.
-- V1199의 이름 없는 CHECK(assistant_slot BETWEEN 1 AND 5)는 MySQL이 codi_delegations_chk_1 로 이름 붙였다.
-- 기존 행(1~5)은 그대로 유효하다.
ALTER TABLE codi_delegations DROP CHECK codi_delegations_chk_1;
ALTER TABLE codi_delegations ADD CONSTRAINT ck_codi_delegations_slot CHECK (assistant_slot BETWEEN 1 AND 10);
