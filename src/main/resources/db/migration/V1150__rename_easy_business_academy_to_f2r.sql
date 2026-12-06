-- 2026-11-25 상호 변경(사업자등록번호 동일): 압구정에듀홀릭학원 → F2R 영어 교습소.
-- 같은 장부 사업체(code='ACADEMY', V973에서 생성)의 표시 이름만 바꾼다.
-- code·business_id·기존 거래·분개는 그대로 이어진다(장부 분리 없음).
-- 이미 바뀌어 있으면 아무것도 하지 않는다.
UPDATE easy_businesses
   SET name = 'F2R 영어 교습소'
 WHERE code = 'ACADEMY'
   AND name = '압구정에듀홀릭학원';
