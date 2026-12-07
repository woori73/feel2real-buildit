-- Fictional notices for the isolated acceptance database. Links identify the official portal only.
INSERT INTO gov_support_announcements
    (source, external_id, title, url, apply_end_date, target_text, summary_text, matched_profiles,
     match_keywords, first_seen_at, last_seen_at)
SELECT 'CODI_EXAMPLE', sample.code, CONCAT('[예시] ', sample.title), 'https://www.bizinfo.go.kr/',
       DATE_ADD(CURRENT_DATE, INTERVAL sample.days_left DAY), sample.target, sample.benefit,
       'ACADEMY', '소상공인', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM (
    SELECT 'DEMO-PRINT' code, '교육자료 인쇄 지원' title, 9 days_left,
           '지역 교습소' target, '인쇄비 예시 20만원. 관내 등록 여부 확인 필요.' benefit
    UNION ALL SELECT 'DEMO-DEVICE', '스마트기기 대여', 3,
           '소상공인 학원', '수업용 기기 대여. 사업장 소재지 확인 필요.'
    UNION ALL SELECT 'DEMO-PROMO', '온라인 홍보 교육', 6,
           '소상공인', '홍보 교육비 지원. 업력 요건 확인 필요.'
) sample
WHERE DATABASE() = 'feel2real_codi_staging'
  AND NOT EXISTS (SELECT 1 FROM gov_support_announcements a
                  WHERE a.source = 'CODI_EXAMPLE' AND a.external_id = sample.code);
