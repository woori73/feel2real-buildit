-- 틀린 문항 함께 점검 e2e(exam-review.spec.js)용 합성 자료. 로컬 테스트 DB에만 쓴다(운영 DB 금지).
-- 가명 사업체 1곳 + 가명 재원생 1명. 다시 넣어도 한 줄씩만 남는다.
INSERT INTO easy_businesses (code, name, active, sort_order) VALUES ('E2E_REVIEW', '가명 점검학원', TRUE, 99)
  ON DUPLICATE KEY UPDATE active = TRUE;
INSERT INTO easy_students (name, school, grade, status)
  SELECT '가명 점검학생', '가명중', 2, 'ENROLLED' FROM DUAL
  WHERE NOT EXISTS (SELECT 1 FROM easy_students WHERE name = '가명 점검학생');
