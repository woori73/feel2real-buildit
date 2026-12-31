-- 모의고사 위키 과목 구분(원장 지시 2026-12-25). 지금까지 올린 자료는 모두 영어다.
ALTER TABLE wiki_exam_originals
  ADD COLUMN subject VARCHAR(20) NOT NULL DEFAULT 'ENGLISH' AFTER doc_type;
