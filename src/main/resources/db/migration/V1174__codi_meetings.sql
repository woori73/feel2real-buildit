-- 코디 화상 만남 기록·요약 (DEMO_FEATURES_r1 §8). 원문 받아쓰기는 F2R DB에만 둔다.
CREATE TABLE codi_meetings (
  id VARCHAR(36) PRIMARY KEY,
  host_user_id BIGINT NOT NULL,
  business_id BIGINT NULL,
  student_id BIGINT NULL,
  guest_user_id BIGINT NULL,
  purpose VARCHAR(16) NOT NULL,
  title VARCHAR(120) NOT NULL,
  host_label VARCHAR(40) NOT NULL,
  guest_label VARCHAR(40) NOT NULL,
  starts_at DATETIME(6) NOT NULL,
  meet_uri VARCHAR(300) NOT NULL,
  meet_space VARCHAR(120) NULL,
  host_token VARCHAR(64) NOT NULL UNIQUE,
  guest_token VARCHAR(64) NOT NULL UNIQUE,
  host_consent VARCHAR(10) NULL,
  guest_consent VARCHAR(10) NULL,
  status VARCHAR(16) NOT NULL,
  transcript_source VARCHAR(16) NULL,
  summary_json MEDIUMTEXT NULL,
  lesson_record_id BIGINT NULL,
  created_at DATETIME(6) NOT NULL,
  ended_at DATETIME(6) NULL,
  INDEX codi_meetings_host (host_user_id, starts_at),
  INDEX codi_meetings_guest (guest_user_id, starts_at)
);
CREATE TABLE codi_meeting_segments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  meeting_id VARCHAR(36) NOT NULL,
  speaker VARCHAR(8) NOT NULL,
  text VARCHAR(4000) NOT NULL,
  spoken_at DATETIME(6) NOT NULL,
  INDEX codi_meeting_segments_meeting (meeting_id, spoken_at)
);
