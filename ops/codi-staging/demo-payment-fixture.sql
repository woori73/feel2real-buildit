-- Run only on the isolated rehearsal database. Re-running preserves a paid example.
START TRANSACTION;
SET @demo_business = (
  SELECT IF(COUNT(*) = 1, MIN(l.business_id), NULL)
  FROM academy_easy_business_links l JOIN academies a ON a.academy_id=l.academy_id
  JOIN users u ON u.user_id=a.tutor_user_id
  WHERE DATABASE()='feel2real_codi_staging' AND u.login_id='codi-env-pilot'
);
INSERT INTO easy_students (name, memo)
SELECT '시연별', 'CODI_DEMO_ONLY' FROM DUAL WHERE @demo_business IS NOT NULL
AND NOT EXISTS (SELECT 1 FROM easy_students WHERE memo='CODI_DEMO_ONLY');
INSERT INTO easy_tuition_payments (business_id,student_id,target_month,billed_amount,memo)
SELECT @demo_business, s.student_id, DATE_FORMAT(CURRENT_DATE, '%Y-%m'), 1200, 'CODI_DEMO_ONLY'
FROM easy_students s WHERE s.name='시연별' AND s.memo='CODI_DEMO_ONLY' AND @demo_business IS NOT NULL
AND NOT EXISTS (SELECT 1 FROM easy_tuition_payments p WHERE p.business_id=@demo_business
    AND p.student_id=s.student_id AND p.target_month=DATE_FORMAT(CURRENT_DATE, '%Y-%m'));
COMMIT;
