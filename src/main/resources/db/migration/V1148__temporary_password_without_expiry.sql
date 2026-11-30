-- 사용자 요청(2026-11-30): 임시 비밀번호의 72시간 제한 제거.
-- 발급 감사 기록은 보존하며 새 발급 건은 만료일 NULL(기간 제한 없음).
ALTER TABLE temporary_password_issues MODIFY COLUMN expires_at DATETIME(6) NULL;
-- 이미 발급된 임시 비밀번호도 재발급 없이 새 정책을 적용한다.
UPDATE users SET temp_password_expires_at = NULL WHERE password_change_required = 1;
