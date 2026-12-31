-- 학생이 앱에 쓰는 개선 의견을 1,000자까지 받는다(원장 지시 2026-12-25). 지금까지의 글은 그대로다.
ALTER TABLE student_codi_contributions MODIFY COLUMN summary VARCHAR(1000) NOT NULL;
