-- 예비고1 응시 기록 e2e(pre-high-records.spec.js)용 합성 자료. 로컬 테스트 DB에만 쓴다(운영 DB 금지).
-- 가명 사업체(가명 점검학원) + 가명 재원생 1명 + 그 학생으로 가입한 가명 계정(e2e_prehigh, 비밀번호는 dev-seed student와 같다).
-- 다시 넣어도 한 줄씩만 남는다.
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
