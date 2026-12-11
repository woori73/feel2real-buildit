-- 새 응시 기록의 틀린 문항 함께 점검(2026-12-11 원장 요청: 「틀린 문항을 누르면 강사와 학생 함께 점검하는 기능」)
-- 응시 기록(student_exam_results) 한 줄의 틀린 문항마다 한 줄: 오답 이유(한 번 누름)·짧은 메모·점검 완료.
-- 틀린 문항을 모두 점검 완료하면 응시 기록의 checked_at(점검함)을 채운다. 지우는 기능은 없다.
CREATE TABLE `student_exam_item_checks` (
    `check_id`    BIGINT       NOT NULL AUTO_INCREMENT,
    `result_id`   BIGINT       NOT NULL,
    `question_id` BIGINT       NOT NULL COMMENT 'tp_questions.question_id(버전 시험은 스냅숏 문항 id)',
    `order_no`    INT          NULL COMMENT '화면 문항 번호(틀린 문항 칩의 번호)',
    `reason`      VARCHAR(16)  NULL COMMENT 'MISTAKE/CONCEPT/TIME/BLANK/OTHER',
    `memo`        VARCHAR(300) NULL,
    `done_by`     BIGINT       NULL,
    `done_at`     DATETIME     NULL COMMENT '점검 완료한 때. NULL이면 아직 점검 중',
    `updated_by`  BIGINT       NOT NULL,
    `created_at`  DATETIME     NOT NULL,
    `updated_at`  DATETIME     NOT NULL,
    PRIMARY KEY (`check_id`),
    UNIQUE KEY `uk_student_exam_item_checks` (`result_id`, `question_id`),
    CONSTRAINT `fk_student_exam_item_checks_result` FOREIGN KEY (`result_id`) REFERENCES `student_exam_results` (`result_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
