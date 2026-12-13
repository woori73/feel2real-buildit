-- 원장 확정 2026-12-12: 교습소(business 1)와 같은 학원에 출판사 장부(business 2)를 연결한다.
-- 연결 화면이 없어 빠져 있던 행 하나만 넣는다. 대상이 없거나 이미 연결돼 있으면 아무것도 하지 않는다.
INSERT INTO academy_easy_business_links (academy_id, business_id, created_by, updated_by)
SELECT l.academy_id, b.business_id, 'V1221', 'V1221'
FROM academy_easy_business_links l
JOIN easy_businesses b ON b.business_id = 2 AND b.name LIKE '%출판사%'
WHERE l.business_id = 1
  AND NOT EXISTS (
    SELECT 1 FROM academy_easy_business_links x
    WHERE x.academy_id = l.academy_id AND x.business_id = b.business_id
  );
