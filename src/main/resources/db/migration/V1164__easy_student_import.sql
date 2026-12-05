ALTER TABLE easy_students
    ADD COLUMN monthly_fee BIGINT NULL,
    ADD CONSTRAINT chk_easy_student_monthly_fee CHECK (monthly_fee >= 0);

-- A 100-row approval plan with Korean memos can exceed TEXT's 65535 bytes.
ALTER TABLE coord_jobs MODIFY COLUMN plan_json MEDIUMTEXT NOT NULL;
