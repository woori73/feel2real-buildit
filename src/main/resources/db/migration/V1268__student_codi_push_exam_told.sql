-- 학원이 만든 예상문제를 새로 배정했을 때 휴대폰에 한 번만 알리기 위한 표시(마지막으로 알린 배정 시각).
ALTER TABLE student_codi_push ADD COLUMN exam_told_at DATETIME(6) NULL AFTER reminded_on;
