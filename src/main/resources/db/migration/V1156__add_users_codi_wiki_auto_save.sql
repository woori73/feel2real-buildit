-- 코디 문제제작: 검수 3곳 PASS 뒤 내신 Wiki 저장을 묻지 않고 바로 할지(원장 지시 2026-12-02, 기본 켜짐).
ALTER TABLE users
  ADD COLUMN codi_wiki_auto_save TINYINT(1) NOT NULL DEFAULT 1;
