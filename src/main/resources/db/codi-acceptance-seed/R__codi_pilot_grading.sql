-- Replenish a consumed synthetic sheet at staging startup. ${flyway:timestamp}
-- Only loaded by the isolated 8083 profile. Use one existing member of the pilot owner's academy.
INSERT INTO easy_grading_records
    (business_id, student_id, graded_on, subject_area, material, status, source, created_by)
WITH pilot AS (
    SELECT DISTINCT link.business_id
    FROM academy_easy_business_links link
    JOIN academies a ON a.academy_id = link.academy_id
    JOIN users u ON u.user_id = a.tutor_user_id
    WHERE u.login_id = 'codi-env-pilot' AND DATABASE() = 'feel2real_codi_staging'
), members AS (
    SELECT c.business_id, m.student_id FROM easy_class_members m JOIN easy_classes c ON c.class_id = m.class_id
    UNION SELECT business_id, student_id FROM easy_student_weekday_schedules
    UNION SELECT business_id, student_id FROM easy_tuition_payments
    UNION SELECT business_id, student_id FROM easy_attendance_events
    UNION SELECT business_id, student_id FROM easy_grading_records
    UNION SELECT business_id, student_id FROM easy_lesson_records
)
SELECT p.business_id, s.student_id, CURRENT_DATE, '수학', '코디 합격시험 가명 사칙연산', 'PENDING', 'WEB', 'codi-acceptance'
FROM pilot p
JOIN members m ON m.business_id = p.business_id
JOIN easy_students s ON s.student_id = m.student_id
WHERE (SELECT COUNT(*) FROM pilot) = 1 AND s.student_id <> 46 AND s.status = 'ENROLLED'
  AND NOT EXISTS (SELECT 1 FROM easy_grading_records g WHERE g.business_id = p.business_id
                  AND g.status = 'PENDING' AND g.created_by = 'codi-acceptance' AND g.material = '코디 합격시험 가명 사칙연산')
ORDER BY (SELECT COUNT(*) FROM members peer JOIN easy_students other ON other.student_id = peer.student_id
          WHERE peer.business_id = p.business_id AND other.name = s.name), s.student_id
LIMIT 1;
