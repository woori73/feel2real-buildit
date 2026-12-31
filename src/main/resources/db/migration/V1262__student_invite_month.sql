-- 학생 초대 링크를 한 달 동안 쓴다(원장 지시 2026-12-23). 이미 보낸 살아 있는 링크도 만든 날부터 30일로 맞춘다.
UPDATE student_invite_batches
SET expires_at = CASE WHEN expires_at > UTC_TIMESTAMP(6) THEN DATE_ADD(expires_at, INTERVAL 29 DAY) ELSE expires_at END,
    link_expires_at = DATE_ADD(link_expires_at, INTERVAL 23 DAY)
WHERE link_expires_at > UTC_TIMESTAMP(6);
