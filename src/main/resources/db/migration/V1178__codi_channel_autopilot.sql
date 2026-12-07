-- 코디 채널 관리(docs/codi/CHANNEL_AUTOPILOT_r1.md): 유튜브·인스타 계정에 인강 쇼츠를 예약대로 채우고 관리한다.
-- 새 테이블 5개만 추가한다(기존 테이블 변경 없음). 되돌리기: db/rollback/V1178__codi_channel_autopilot_down.sql.
-- 토큰은 AES-GCM 암호문만 저장한다(SnsTokenCipher, SNS_TOKEN_KEY_BASE64). 학생 실명·댓글 작성자 이름은 저장하지 않는다.

CREATE TABLE codi_channel_accounts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  owner_user_id BIGINT NOT NULL,
  platform VARCHAR(20) NOT NULL,
  external_id VARCHAR(100) NULL,
  display_name VARCHAR(150) NULL,
  access_token_enc TEXT NULL,
  refresh_token_enc TEXT NULL,
  token_expires_at DATETIME NULL,
  status VARCHAR(20) NOT NULL,
  last_error VARCHAR(500) NULL,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  CONSTRAINT uk_codi_channel_account UNIQUE (owner_user_id, platform)
);

CREATE TABLE codi_channel_schedules (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  owner_user_id BIGINT NOT NULL,
  title VARCHAR(150) NOT NULL,
  topic VARCHAR(500) NOT NULL,
  platforms VARCHAR(40) NOT NULL,
  days_of_week VARCHAR(40) NOT NULL,
  run_time TIME NOT NULL,
  format VARCHAR(20) NOT NULL,
  length_sec INT NOT NULL,
  auto_publish BOOLEAN NOT NULL DEFAULT FALSE,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  last_run_on DATE NULL,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL
);
CREATE INDEX ix_codi_channel_schedules_owner ON codi_channel_schedules(owner_user_id);
CREATE INDEX ix_codi_channel_schedules_enabled ON codi_channel_schedules(enabled);

CREATE TABLE codi_channel_posts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  schedule_id BIGINT NULL,
  owner_user_id BIGINT NOT NULL,
  platform VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL,
  planned_on DATE NULL,
  source_event_id VARCHAR(100) NULL,
  episode_topic VARCHAR(300) NULL,
  lecture_job_id VARCHAR(36) NULL,
  video_file_id VARCHAR(64) NULL,
  title VARCHAR(150) NULL,
  description TEXT NULL,
  hashtags VARCHAR(600) NULL,
  copy_source VARCHAR(20) NULL,
  note VARCHAR(500) NULL,
  media_token VARCHAR(64) NULL,
  container_id VARCHAR(100) NULL,
  external_id VARCHAR(100) NULL,
  external_url VARCHAR(300) NULL,
  publish_attempts INT NOT NULL DEFAULT 0,
  fail_reason VARCHAR(500) NULL,
  views BIGINT NULL,
  likes BIGINT NULL,
  comments BIGINT NULL,
  stats_at DATETIME NULL,
  approved_at DATETIME NULL,
  published_at DATETIME NULL,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  CONSTRAINT uk_codi_channel_post_run UNIQUE (schedule_id, planned_on, platform),
  CONSTRAINT uk_codi_channel_post_media UNIQUE (media_token),
  CONSTRAINT uk_codi_channel_post_event UNIQUE (source_event_id, platform)
);
CREATE INDEX ix_codi_channel_posts_owner ON codi_channel_posts(owner_user_id, created_at);
CREATE INDEX ix_codi_channel_posts_status ON codi_channel_posts(status, updated_at);

CREATE TABLE codi_channel_comment_replies (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  post_id BIGINT NOT NULL,
  owner_user_id BIGINT NOT NULL,
  platform VARCHAR(20) NOT NULL,
  comment_id VARCHAR(100) NOT NULL,
  comment_text VARCHAR(1000) NOT NULL,
  draft_reply VARCHAR(1000) NOT NULL,
  draft_source VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL,
  external_reply_id VARCHAR(100) NULL,
  fail_reason VARCHAR(500) NULL,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  CONSTRAINT uk_codi_channel_reply_comment UNIQUE (post_id, comment_id)
);
CREATE INDEX ix_codi_channel_replies_owner ON codi_channel_comment_replies(owner_user_id, status);

CREATE TABLE codi_channel_reports (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  owner_user_id BIGINT NOT NULL,
  week_start DATE NOT NULL,
  summary_text TEXT NOT NULL,
  summary_json TEXT NOT NULL,
  created_at DATETIME NOT NULL,
  CONSTRAINT uk_codi_channel_report_week UNIQUE (owner_user_id, week_start)
);
