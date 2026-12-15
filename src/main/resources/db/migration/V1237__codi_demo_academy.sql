-- V1237: 코디 시연 학원(가명) — 원장 승인 2026-12-15, 카톡 수강료 청구 시연(2026-12-16)용.
--   · 로그인 ID가 정확히 아래 값인 계정 한 개에만 작동한다. 그 계정이 없으면(로컬·시험 DB) 아무것도 바꾸지 않는다.
--   · 그 계정을 원장(TUTOR)으로 바꾸고, 비공개(DRAFT) 학원 「시연 학원」, 장부 사업체(ACADEMY-<학원 id>),
--     가명 학생 「시연별」(학부모 번호 없음), 2026년 12월 시연 청구 1,200원(메모 CODI_DEMO_ONLY)을 만든다.
--   · 실제 학원·학생·청구는 건드리지 않는다. 시연 학원 id는 CodiDemoAcademy가 같은 로그인 ID로 찾는다
--     (설정 buildit.codi-demo.owner-login-id). 다시 실행해도 같은 결과다(멱등).

SET NAMES utf8mb4;
SET CHARACTER SET utf8mb4;

-- 문자열은 변수 대신 리터럴로 비교한다(세션 변수와 컬럼의 정렬 규칙이 달라 비교 오류가 나지 않도록).
SET @demo_user := (SELECT `user_id` FROM `users` WHERE `login_id` = 'g_2091499ba395475e81d72bd8dcfa2198');

-- ── 원장 권한 (학생으로 가입된 경우만 바꾼다) ──
UPDATE `users`
   SET `role` = 'TUTOR', `updated_by` = 'V1237'
 WHERE `user_id` = @demo_user AND `role` = 'STUDENT';

-- ── 학원 (비공개 DRAFT: 공개 목록·사이트맵에 나오지 않는다. 이미 학원이 있으면 그대로 쓴다) ──
INSERT INTO `academies`
    (`tutor_user_id`, `slug`, `handle`, `name`, `logo_storage_key`, `intro`, `status`, `is_visible`,
     `created_by`, `updated_by`)
SELECT u.`user_id`, CONCAT('codi-demo-', u.`user_id`), NULL, '시연 학원', '/storage/sample/academy-logo.png', '',
       'DRAFT', TRUE, 'V1237', 'V1237'
  FROM `users` u
 WHERE u.`user_id` = @demo_user AND u.`role` = 'TUTOR'
   AND NOT EXISTS (SELECT 1 FROM `academies` a WHERE a.`tutor_user_id` = u.`user_id`);

SET @demo_academy := (SELECT `academy_id` FROM `academies` WHERE `tutor_user_id` = @demo_user);

-- ── 장부 사업체와 학원 연결 (EasyAcademyProvisioning.ensureLinked와 같은 모양) ──
INSERT INTO `easy_businesses` (`code`, `name`, `active`, `sort_order`, `created_by`, `updated_by`)
SELECT CONCAT('ACADEMY-', @demo_academy), '시연 학원', TRUE, 1000, 'V1237', 'V1237'
  FROM DUAL
 WHERE @demo_academy IS NOT NULL
   AND NOT EXISTS (SELECT 1 FROM `academy_easy_business_links` l WHERE l.`academy_id` = @demo_academy)
   AND NOT EXISTS (SELECT 1 FROM `easy_businesses` b WHERE BINARY b.`code` = BINARY CONCAT('ACADEMY-', @demo_academy));

INSERT INTO `academy_easy_business_links` (`academy_id`, `business_id`, `created_by`, `updated_by`)
SELECT @demo_academy, b.`business_id`, 'V1237', 'V1237'
  FROM `easy_businesses` b
 WHERE @demo_academy IS NOT NULL
   AND BINARY b.`code` = BINARY CONCAT('ACADEMY-', @demo_academy)
   AND NOT EXISTS (SELECT 1 FROM `academy_easy_business_links` l WHERE l.`academy_id` = @demo_academy);

SET @demo_business := (SELECT MIN(l.`business_id`) FROM `academy_easy_business_links` l
                        WHERE l.`academy_id` = @demo_academy);

-- ── 가명 학생 「시연별」 (학부모 번호 없음: 시연 카톡은 내장 가짜 번호로만 간다) ──
-- 학생 원부는 학원 사이에 공유되므로, 이 사업체의 청구로 묶인 시연별이 이미 있으면 새로 만들지 않는다.
SET @demo_student := (SELECT MIN(p.`student_id`) FROM `easy_tuition_payments` p
                        JOIN `easy_students` s ON s.`student_id` = p.`student_id`
                       WHERE p.`business_id` = @demo_business AND s.`name` = '시연별');

INSERT INTO `easy_students` (`name`, `school`, `grade`, `status`, `memo`, `created_by`, `updated_by`)
SELECT '시연별', '', 0, 'ENROLLED', '코디 시연용 가명 학생(V1237)', 'V1237', 'V1237'
  FROM DUAL
 WHERE @demo_business IS NOT NULL AND @demo_student IS NULL;

SET @demo_student := COALESCE(@demo_student, IF(@demo_business IS NOT NULL AND ROW_COUNT() = 1, LAST_INSERT_ID(), NULL));

-- ── 2026년 12월 시연 청구 1,200원 (CodiDemoTuition.AMOUNT·MEMO와 같아야 한다) ──
INSERT INTO `easy_tuition_payments`
    (`student_id`, `business_id`, `target_month`, `billed_amount`, `paid_amount`, `memo`, `created_by`, `updated_by`)
SELECT @demo_student, @demo_business, '2026-12', 1200, 0, 'CODI_DEMO_ONLY', 'V1237', 'V1237'
  FROM DUAL
 WHERE @demo_student IS NOT NULL AND @demo_business IS NOT NULL
   AND NOT EXISTS (SELECT 1 FROM `easy_tuition_payments` p
                    WHERE p.`student_id` = @demo_student AND p.`business_id` = @demo_business
                      AND p.`target_month` = '2026-12');
