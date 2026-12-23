-- 원장 지시 2026-12-23: 학생 링크는 기한 없이 쓰고, 코드를 재발급해도 이전 링크·로그인이 막히지 않게 한다.
UPDATE student_invite_batches
   SET expires_at = DATE_ADD(expires_at, INTERVAL 10 YEAR), link_expires_at = DATE_ADD(link_expires_at, INTERVAL 10 YEAR)
 WHERE link_expires_at > UTC_TIMESTAMP() AND expires_at > UTC_TIMESTAMP();

-- 재발급으로 바뀐 코드(폐기 시각 = 새 코드 발급 시각)만 이어 준다. 원장이 폐기한 코드는 그대로 막힌다.
UPDATE student_app_codes o
  JOIN student_app_codes n ON n.business_id = o.business_id AND n.student_id = o.student_id
                          AND n.status = 'ACTIVE' AND n.issued_at = o.revoked_at
   SET o.status = 'REPLACED'
 WHERE o.status = 'REVOKED';
