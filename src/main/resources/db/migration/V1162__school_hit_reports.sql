CREATE TABLE hit_reports (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    business_id BIGINT NOT NULL,
    school VARCHAR(80) NOT NULL,
    grade INT NOT NULL,
    exam_year INT NOT NULL,
    semester INT NOT NULL,
    exam_type VARCHAR(10) NOT NULL,
    subject VARCHAR(40) NOT NULL,
    total_questions INT NOT NULL,
    basis_type VARCHAR(10) NOT NULL,
    basis_note VARCHAR(160),
    status VARCHAR(12) NOT NULL,
    share_token VARCHAR(36) UNIQUE,
    trend_summary TEXT NOT NULL,
    prepared_summary TEXT NOT NULL,
    prepared_rounds INT NOT NULL,
    prepared_questions INT NOT NULL,
    student_summary JSON,
    confirmed_at DATETIME(6),
    confirmed_by BIGINT,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    revision BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    INDEX ix_hit_reports_business (business_id, deleted, id),
    FOREIGN KEY (business_id) REFERENCES easy_businesses(business_id)
);

CREATE TABLE hit_report_items (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    report_id BIGINT NOT NULL,
    question_no INT NOT NULL,
    question_type VARCHAR(32) NOT NULL,
    note VARCHAR(80),
    in_basis BOOLEAN NOT NULL,
    verdict VARCHAR(12) NOT NULL,
    suggested_verdict VARCHAR(12),
    suggested_round INT,
    suggested_question INT,
    suggested_type VARCHAR(32),
    evidence_round INT,
    evidence_question INT,
    evidence_type VARCHAR(32),
    decided_by BIGINT,
    decided_at DATETIME(6),
    UNIQUE (report_id, question_no),
    FOREIGN KEY (report_id) REFERENCES hit_reports(id)
);

CREATE TABLE hit_report_events (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    report_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    action VARCHAR(16) NOT NULL,
    previous_value JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    FOREIGN KEY (report_id) REFERENCES hit_reports(id)
);
