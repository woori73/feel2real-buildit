-- 예비고1 디지털 영어 모의고사(1~7부) 응시도 새 응시 기록에 남긴다(2026-12-12 원장 승인).
-- 예비고1 응시는 브라우저 세션 응시라 tp_attempts 줄이 없다. 그래서
--   attempt_id  : 비울 수 있게 한다(예비고1 기록만 NULL, 기존 줄은 그대로).
--   attempt_key : 예비고1 응시 번호(UUID). 한 응시에 한 줄(같은 응시를 여러 번 알려도 기록은 하나).
--   answer_sheet: 문항별 고른 답·정답(JSON). 해설은 이 답안지 + 부·회차·문항 번호로 문항 자료에서 다시 만든다.
-- 새 열은 모두 NULL로 시작하므로 기존 줄과 부딪히지 않는다(한 단계로 끝나는 변경).
ALTER TABLE `student_exam_results`
    MODIFY `attempt_id` BIGINT NULL COMMENT 'tp_attempts.attempt_id(예비고1 기록은 NULL)',
    ADD COLUMN `attempt_key` VARCHAR(64) NULL COMMENT '예비고1 응시 번호(UUID)' AFTER `attempt_id`,
    ADD COLUMN `answer_sheet` MEDIUMTEXT NULL COMMENT '예비고1 답안지 JSON [{"section":"READING","number":1,"chosen":3,"answer":2}]' AFTER `wrong_items`,
    ADD UNIQUE KEY `uk_student_exam_results_attempt_key` (`attempt_key`);
