ALTER TABLE tp_exam_assignments MODIFY COLUMN closes_at DATETIME(6) NULL;

ALTER TABLE tp_exam_assignment_students
  ADD COLUMN removed_at DATETIME(6) NULL,
  ADD COLUMN hidden_at DATETIME(6) NULL;

CREATE TABLE tp_attempt_question_marks (
  mark_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  attempt_id BIGINT NOT NULL,
  question_id BIGINT NOT NULL,
  previous_points INT NULL,
  new_points INT NULL,
  changed_by BIGINT NOT NULL,
  changed_at DATETIME(6) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  KEY idx_tp_attempt_question_marks_lookup (attempt_id, question_id, mark_id),
  FOREIGN KEY (attempt_id) REFERENCES tp_attempts(attempt_id),
  FOREIGN KEY (question_id) REFERENCES tp_questions(question_id)
);
