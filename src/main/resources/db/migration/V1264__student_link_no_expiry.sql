-- 원장 지시 2026-12-23 「오늘 만든 링크 전부 삭제하고 새로 링크 만들어 테스트」: 그날 만든 학원(1) 링크만 끝낸다. 학생 로그인·코드·기록은 그대로다.
UPDATE student_invite_links l
  JOIN student_invite_batches b ON b.batch_id = l.batch_id
  JOIN coord_jobs j ON j.business_id = b.business_id AND j.created_at >= '2026-12-23 00:00:00'
                   AND INSTR(j.result_json, CONCAT('/dashboard/student-invites/', b.batch_id) COLLATE utf8mb4_bin) > 0
   SET l.invite_status = 'EXPIRED', l.token_hash = NULL, l.encrypted_token = NULL,
       b.expires_at = UTC_TIMESTAMP(), b.link_expires_at = UTC_TIMESTAMP()
 WHERE b.business_id = 1;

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
