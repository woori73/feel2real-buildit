CREATE TABLE coord_grading_events (
    event_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    grading_id BIGINT NULL,
    CONSTRAINT uq_coord_grading_event_id UNIQUE (grading_id),
    CONSTRAINT fk_coord_grading_event_record FOREIGN KEY (grading_id)
        REFERENCES easy_grading_records (grading_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- Old coordinator drafts had a date, but no independent exam reference. Keep all past rows and
-- return the earliest existing grading when the same student/date is submitted again.
INSERT INTO coord_grading_events (event_key, grading_id)
SELECT SHA2(CONCAT(business_id, '|', student_id, '|MCP|D:', DATE_FORMAT(event_day, '%Y-%m-%d')), 256),
       first_id
FROM (
    SELECT g.business_id, g.student_id, COALESCE(l.lesson_date, g.graded_on) AS event_day, MIN(g.grading_id) AS first_id
    FROM easy_grading_records g
    LEFT JOIN easy_lesson_records l ON l.lesson_record_id = g.lesson_record_id
                                    AND l.business_id = g.business_id AND l.student_id = g.student_id
    WHERE g.source = 'MCP'
    GROUP BY g.business_id, g.student_id, COALESCE(l.lesson_date, g.graded_on)
) AS historical_events;
