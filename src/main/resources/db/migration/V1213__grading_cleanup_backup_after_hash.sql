-- 채점 기록 정리 백업에 「고친 뒤 값」 지문을 더한다 (2026-12-11).
-- 되돌리기(f2r_undo)는 지금 값이 이 지문과 같을 때만 그 줄을 돌린다 — 정리 뒤 선생님이 고친 기록은 덮어쓰지 않는다.
-- after_hash = SHA-256(hex) of JSON [status, total_count, correct_count, wrong_items] (응시 기록은 status=null).
-- 이 파일 전에 만든 백업은 NULL → 안전한지 알 수 없으므로 되돌리기에서 건너뛰고 건수로 알린다.
ALTER TABLE `grading_cleanup_backups`
    ADD COLUMN `after_hash` CHAR(64) NULL AFTER `wrong_items`;
