-- 정부지원코디: 기업마당 공식 API 공고(월·목 07:10 KST 수집)와 수집 실행 기록.
-- 사용자가 만드는 객체가 아니다. 마감 후 180일이 지난 공고는 수집 스케줄에서 물리 삭제한다.
CREATE TABLE gov_support_announcements (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    source VARCHAR(20) NOT NULL,
    external_id VARCHAR(100) NOT NULL,
    title VARCHAR(500) NOT NULL,
    url VARCHAR(1000),
    ministry VARCHAR(200),
    agency VARCHAR(200),
    apply_period_text VARCHAR(200),
    apply_end_date DATE,
    target_text VARCHAR(500),
    summary_text TEXT,
    field VARCHAR(100),
    hashtags VARCHAR(1000),
    posted_at DATETIME(6),
    matched_profiles VARCHAR(50),
    match_keywords VARCHAR(500),
    first_seen_at DATETIME(6) NOT NULL,
    last_seen_at DATETIME(6) NOT NULL,
    UNIQUE KEY uk_gov_support_source_external (source, external_id),
    INDEX ix_gov_support_first_seen (first_seen_at),
    INDEX ix_gov_support_apply_end (apply_end_date)
);

CREATE TABLE gov_support_collection_runs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    source VARCHAR(20) NOT NULL,
    started_at DATETIME(6) NOT NULL,
    finished_at DATETIME(6),
    received_count INT NOT NULL DEFAULT 0,
    new_count INT NOT NULL DEFAULT 0,
    status VARCHAR(10) NOT NULL,
    error_message VARCHAR(500),
    INDEX ix_gov_support_runs_started (started_at)
);
