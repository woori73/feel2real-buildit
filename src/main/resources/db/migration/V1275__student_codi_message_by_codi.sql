-- 「선생님과 이야기」 방에서 코디가 쓴 글(원장 지시 2026-12-24: 수행평가 이야기에 학생·선생님·코디 셋이 함께).
ALTER TABLE student_codi_messages ADD COLUMN by_codi BOOLEAN NOT NULL DEFAULT FALSE;
