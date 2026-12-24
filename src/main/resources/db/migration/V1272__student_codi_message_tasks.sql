-- 주고받은 글에 「한 일」을 붙인다(원장 지시 2026-12-24). 종류는 HOMEWORK부터 시작하고, ref_id는 그 일을 적은 기록 번호, result는 학원이 확인한 결과.
ALTER TABLE student_codi_messages
  ADD COLUMN task_kind VARCHAR(20) NULL,
  ADD COLUMN task_ref_id BIGINT NULL,
  ADD COLUMN task_result VARCHAR(20) NULL;
