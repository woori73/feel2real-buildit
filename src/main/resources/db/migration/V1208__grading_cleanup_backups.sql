-- 디지털 모의고사 채점 기록 정리(f2r_grading_cleanup) 백업 (원장 승인 2026-12-11).
-- 정리 확정 때 바꾸기 전 값을 한 줄씩 남긴다. batch_id = 그 확정의 묶음 번호(coord_jobs.result_json.batchId).
-- 되돌리기: 10분 안에는 f2r_undo, 그 뒤에는 docs/DOMAIN.md 「채점 기록 정리 백업」의 복원 SQL.
-- target_table: easy_grading_records(status·total_count·correct_count·wrong_items) / student_exam_results(total_count·correct_count·wrong_items)
CREATE TABLE `grading_cleanup_backups` (
    `backup_id`     BIGINT       NOT NULL AUTO_INCREMENT,
    `batch_id`      VARCHAR(36)  NOT NULL,
    `business_id`   BIGINT       NOT NULL,
    `target_table`  VARCHAR(30)  NOT NULL,
    `row_id`        BIGINT       NOT NULL,
    `status`        VARCHAR(10)  NULL,
    `total_count`   INT          NULL,
    `correct_count` INT          NULL,
    `wrong_items`   MEDIUMTEXT   NULL,
    `created_at`    DATETIME     NOT NULL,
    PRIMARY KEY (`backup_id`),
    INDEX `idx_grading_cleanup_backups_batch` (`batch_id`),
    INDEX `idx_grading_cleanup_backups_row` (`target_table`, `row_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
