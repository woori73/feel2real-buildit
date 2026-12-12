-- ONLY: task-local unified-ai-mysql / f2r_unified_test + ac_unified_test.
USE ac_unified_test;
INSERT INTO rea_academies(id,name,active,created_at) VALUES(7,'새봄 영어학원',1,NOW()),(8,'다른 학원 격리검증',1,NOW()) ON DUPLICATE KEY UPDATE active=1;
INSERT INTO rea_members(id,academy_id,role,name,auth_key,active,failed_login_attempts,created_at) VALUES(101,7,'ACADEMY_OWNER','테스트 원장','local-only-owner-101',1,0,NOW()),(102,7,'TEACHER','테스트 강사','local-only-teacher-102',1,0,NOW()),(103,8,'ACADEMY_OWNER','다른 학원 원장','local-only-owner-103',1,0,NOW()) ON DUPLICATE KEY UPDATE active=1;
INSERT INTO rea_students(id,academy_id,name,grade,school_name,auth_key,active,created_at) VALUES(1,7,'김하늘','중2','새봄중','local-only-student-1',1,NOW()),(2,8,'다른학원 학생','중1','테스트중','local-only-student-2',1,NOW()) ON DUPLICATE KEY UPDATE active=1;
USE f2r_unified_test;
UPDATE users SET password=(SELECT pwd FROM (SELECT password AS pwd FROM users WHERE user_id=5) AS local_pwd) WHERE user_id IN(3,7);
INSERT INTO academy_easy_business_links(academy_id,business_id,created_at) VALUES(3,1,NOW()),(1,2,NOW()) ON DUPLICATE KEY UPDATE created_at=created_at;

UPDATE easy_businesses SET name='새봄 학원 장부 (테스트)' WHERE business_id=1;
UPDATE easy_businesses SET name='다른 사업체 격리검증' WHERE business_id=2;

-- 틀린 문항 함께 점검(exam-review.spec.js): fixtures/exam-review.sql과 같은 가명 사업체·가명 재원생. CI는 이 파일만 넣는다.
INSERT INTO easy_businesses (code, name, active, sort_order) VALUES ('E2E_REVIEW', '가명 점검학원', TRUE, 99)
  ON DUPLICATE KEY UPDATE active = TRUE;
INSERT INTO easy_students (name, school, grade, status)
  SELECT '가명 점검학생', '가명중', 2, 'ENROLLED' FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM easy_students WHERE name = '가명 점검학생');

-- 예비고1 응시 기록(pre-high-records.spec.js): fixtures/pre-high-records.sql과 같은 가명 재원생·가명 계정. CI는 이 파일만 넣는다.
INSERT INTO easy_businesses (code, name, active, sort_order) VALUES ('E2E_REVIEW', '가명 점검학원', TRUE, 99)
  ON DUPLICATE KEY UPDATE active = TRUE;
INSERT INTO easy_students (name, school, grade, status)
  SELECT '가명 예비고학생', '가명중', 3, 'ENROLLED' FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM easy_students WHERE name = '가명 예비고학생');
INSERT IGNORE INTO users (login_id, password, name, nickname, email, role)
  SELECT 'e2e_prehigh', u.password, '가명 예비고', 'e2e_prehigh', 'e2e_prehigh@example.com', 'STUDENT'
  FROM users u WHERE u.login_id = 'student';
INSERT IGNORE INTO enrolled_signup_approvals
  (student_id, business_id, approved_by, method, notice_version, expires_at, used_at, used_by)
  SELECT s.student_id, b.business_id, a.user_id, 'paper', '2026-11-24', DATE_ADD(NOW(), INTERVAL 48 HOUR), NOW(), p.user_id
  FROM easy_students s
  JOIN easy_businesses b ON b.code = 'E2E_REVIEW'
  JOIN users a ON a.login_id = 'admin'
  JOIN users p ON p.login_id = 'e2e_prehigh'
  WHERE s.name = '가명 예비고학생';
