CREATE TABLE tp_exam_versions (
  version_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  exam_id BIGINT NOT NULL,
  version_no INT NOT NULL,
  content_hash CHAR(64) NOT NULL,
  snapshot_json LONGTEXT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  UNIQUE KEY uk_tp_exam_version_number (exam_id, version_no),
  FOREIGN KEY (exam_id) REFERENCES tp_exams(exam_id)
);

-- Keep source IDs valid for tp_attempt_answers even before a versioned attempt starts.
CREATE TABLE tp_exam_version_questions (
  version_id BIGINT NOT NULL,
  question_id BIGINT NOT NULL,
  PRIMARY KEY (version_id, question_id),
  FOREIGN KEY (version_id) REFERENCES tp_exam_versions(version_id),
  FOREIGN KEY (question_id) REFERENCES tp_questions(question_id)
);

CREATE TABLE tp_exam_assignments (
  assignment_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  version_id BIGINT NOT NULL,
  business_id BIGINT NOT NULL,
  class_id BIGINT NULL,
  cohort_name VARCHAR(60) NOT NULL,
  opens_at DATETIME(6) NOT NULL,
  closes_at DATETIME(6) NOT NULL,
  created_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  KEY idx_tp_exam_assignments_business (business_id, assignment_id),
  FOREIGN KEY (version_id) REFERENCES tp_exam_versions(version_id),
  FOREIGN KEY (business_id) REFERENCES easy_businesses(business_id),
  FOREIGN KEY (class_id) REFERENCES easy_classes(class_id)
);

CREATE TABLE tp_exam_assignment_students (
  assignment_id BIGINT NOT NULL,
  student_id BIGINT NOT NULL,
  PRIMARY KEY (assignment_id, student_id),
  KEY idx_tp_exam_assignment_students_student (student_id, assignment_id),
  FOREIGN KEY (assignment_id) REFERENCES tp_exam_assignments(assignment_id),
  FOREIGN KEY (student_id) REFERENCES easy_students(student_id)
);

-- Existing attempts use NULL in all three columns. Assigned starts lock their roster row.
ALTER TABLE tp_attempts
  ADD COLUMN assignment_id BIGINT NULL,
  ADD COLUMN exam_version_id BIGINT NULL,
  ADD COLUMN teacher_score INT NULL,
  ADD INDEX idx_tp_attempts_assignment_user (assignment_id, user_id);

CREATE TABLE tp_attempt_score_changes (
  change_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  attempt_id BIGINT NOT NULL,
  previous_score INT NOT NULL,
  new_score INT NOT NULL,
  changed_by BIGINT NOT NULL,
  changed_at DATETIME(6) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  FOREIGN KEY (attempt_id) REFERENCES tp_attempts(attempt_id)
);
