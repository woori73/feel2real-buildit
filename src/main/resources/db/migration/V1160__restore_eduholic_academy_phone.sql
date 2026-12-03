-- 원장 지시 2026-12-03: 교습소 번호를 02-6324-1453으로 다시 바꾼다(V1151의 반대).
-- 대상: 학원 홈페이지 eduholic.feel2real.co.kr (academies.handle = 'eduholic', 「F2R 영어 교습소」)의
--       page_settings.businessInfo.phone — 상담 신청 버튼과 footer 사업자 정보가 같은 값을 쓴다.
-- 공개본(academies)과 작업본(academy_working_copy)을 함께 바꿔, 다음 게시 때 휴대폰 번호로 되돌아가지 않게 한다.
-- 값이 010-8507-1453일 때만 바꾼다(이미 바뀌었으면 아무 일도 하지 않음). 다른 필드·다른 학원은 건드리지 않는다.

UPDATE academies
SET page_settings = JSON_SET(page_settings, '$.businessInfo.phone', '02-6324-1453')
WHERE handle = 'eduholic'
  AND page_settings IS NOT NULL
  AND JSON_UNQUOTE(JSON_EXTRACT(page_settings, '$.businessInfo.phone')) = '010-8507-1453';

UPDATE academy_working_copy wc
JOIN academies a ON a.academy_id = wc.academy_id
SET wc.page_settings_json = JSON_SET(wc.page_settings_json, '$.businessInfo.phone', '02-6324-1453')
WHERE a.handle = 'eduholic'
  AND wc.page_settings_json IS NOT NULL
  AND JSON_VALID(wc.page_settings_json)
  AND JSON_UNQUOTE(JSON_EXTRACT(wc.page_settings_json, '$.businessInfo.phone')) = '010-8507-1453';
