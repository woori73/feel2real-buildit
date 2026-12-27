-- 학생 앱 「내 거울」: 학생이 스스로 정한 목표. 점수·오답은 이미 있는 채점 기록에서 읽고 여기에는 목표만 둔다.
CREATE TABLE student_mirror_goals (
  goal_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  business_id BIGINT NOT NULL,
  student_id BIGINT NOT NULL,
  kind VARCHAR(8) NOT NULL COMMENT 'NAESIN(내신)·MOCK(모의고사)',
  subject VARCHAR(20) NOT NULL,
  exam_title VARCHAR(60) NULL,
  exam_date DATE NULL,
  target_score INT NOT NULL COMMENT '100점 기준',
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  UNIQUE KEY uk_student_mirror_goal (business_id, student_id, kind, subject),
  CONSTRAINT fk_student_mirror_goal_student FOREIGN KEY (student_id) REFERENCES easy_students (student_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
