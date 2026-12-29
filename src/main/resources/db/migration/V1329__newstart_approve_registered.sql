-- 운영자 확정(2026-12-29): 등록한 지피지기 자료는 모두 자동 승인.
-- 1) 본문에 그대로 남은 회원 상환 계좌번호와 예금주 이름을 먼저 가린다.
UPDATE newstart_knowledge_items
   SET content = REGEXP_REPLACE(
         REGEXP_REPLACE(content, '(상환계좌번호는 [^0-9]{0,20})[0-9][0-9-]{8,}[0-9]', '$1[계좌번호 삭제]'),
         '예금주명 [가-힣]{2,5}서민금융진흥원', '예금주명 [이름 삭제] 서민금융진흥원')
 WHERE content LIKE '%상환계좌번호는%예금주명%서민금융진흥원%';

-- 2) 본문이 있는데 승인 대기(REVIEW)로 남은 자료를 이력과 함께 승인한다. 제목만 모은 목록은 그대로 둔다.
INSERT INTO newstart_knowledge_status_log (knowledge_id, from_status, to_status, changed_by, change_reason, created_at)
SELECT knowledge_id, 'REVIEW', 'ACTIVE', 'SYSTEM', '등록 자료 자동 승인(운영자 확정 2026-12-29)', NOW()
  FROM newstart_knowledge_items
 WHERE status = 'REVIEW' AND TRIM(COALESCE(content, '')) <> ''
   AND content NOT LIKE '%본문 및 댓글 미열람%'
   AND COALESCE(tags, '') NOT LIKE '%본문미열람%' AND COALESCE(tags, '') NOT LIKE '%SEARCH_REFERENCE_ONLY%';

UPDATE newstart_knowledge_items
   SET status = 'ACTIVE', updated_by = 'SYSTEM'
 WHERE status = 'REVIEW' AND TRIM(COALESCE(content, '')) <> ''
   AND content NOT LIKE '%본문 및 댓글 미열람%'
   AND COALESCE(tags, '') NOT LIKE '%본문미열람%' AND COALESCE(tags, '') NOT LIKE '%SEARCH_REFERENCE_ONLY%';
