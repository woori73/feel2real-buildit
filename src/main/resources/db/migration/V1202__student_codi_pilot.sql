-- F2R 학원 전용 코디(재원생 파일럿, 2026-12-26 시작). 기존 표에 맞는 자리가 없어 새 표 다섯 개를 만든다.
-- 학생은 student_codi_profiles에만 student_id로 연결되고, 나머지 기록은 익명 ID(anon_id)와 학년만 가진다.
-- 대화 원문과 사진은 어느 표에도 저장하지 않는다.

CREATE TABLE student_codi_profiles (
  profile_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  business_id BIGINT NOT NULL,
  student_id BIGINT NOT NULL,
  anon_id VARCHAR(16) NOT NULL,
  nickname VARCHAR(20) NULL,
  credit_ok BOOLEAN NOT NULL DEFAULT FALSE,
  beta_ok BOOLEAN NOT NULL DEFAULT FALSE,
  -- 학원 홍보용 성과 요약(숫자·사례, 실명 없음)에 내 성과를 넣어도 된다는 동의(만 14세 미만은 보호자 동의 안에서).
  promo_ok BOOLEAN NOT NULL DEFAULT FALSE,
  consent_kind VARCHAR(16) NULL,
  consent_at DATETIME(6) NULL,
  exam_title VARCHAR(60) NULL,
  exam_date DATE NULL,
  created_at DATETIME(6) NOT NULL,
  first_use_at DATETIME(6) NULL,
  UNIQUE KEY uq_student_codi_profile (business_id, student_id),
  UNIQUE KEY uq_student_codi_anon (anon_id)
);

CREATE TABLE student_codi_events (
  event_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  business_id BIGINT NOT NULL,
  anon_id VARCHAR(16) NOT NULL,
  grade INT NULL,
  feature VARCHAR(32) NOT NULL,
  channel VARCHAR(10) NULL,
  outcome VARCHAR(10) NOT NULL,
  latency_ms INT NOT NULL DEFAULT 0,
  input_tokens INT NOT NULL DEFAULT 0,
  output_tokens INT NOT NULL DEFAULT 0,
  cache_read_tokens INT NOT NULL DEFAULT 0,
  cost_milliwon BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL,
  INDEX ix_student_codi_events_time (business_id, created_at),
  INDEX ix_student_codi_events_anon (anon_id, created_at)
);

-- 주간 집계: 학생이 원본 기록을 지우거나 보관 기간이 지나도 남는 숫자.
CREATE TABLE student_codi_usage_weekly (
  business_id BIGINT NOT NULL,
  week_start DATE NOT NULL,
  feature VARCHAR(32) NOT NULL,
  uses INT NOT NULL DEFAULT 0,
  fails INT NOT NULL DEFAULT 0,
  abandons INT NOT NULL DEFAULT 0,
  latency_ms_total BIGINT NOT NULL DEFAULT 0,
  cost_milliwon_total BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (business_id, week_start, feature)
);

-- 코디 함께 만들기: 바라는 점·기능 제안·불편 신고와 대화에서 찾은 요구 후보(분류만), 반영 기록.
CREATE TABLE student_codi_contributions (
  contribution_id BIGINT AUTO_INCREMENT PRIMARY KEY,
  business_id BIGINT NOT NULL,
  anon_id VARCHAR(16) NOT NULL,
  grade INT NULL,
  kind VARCHAR(12) NOT NULL,
  summary VARCHAR(200) NOT NULL,
  rating INT NULL,
  status VARCHAR(10) NOT NULL,
  feature_key VARCHAR(32) NULL,
  release_ref VARCHAR(60) NULL,
  reflected_on DATE NULL,
  created_at DATETIME(6) NOT NULL,
  INDEX ix_student_codi_contrib (business_id, status, created_at),
  INDEX ix_student_codi_contrib_anon (anon_id)
);

CREATE TABLE student_codi_votes (
  business_id BIGINT NOT NULL,
  week_start DATE NOT NULL,
  candidate_key VARCHAR(48) NOT NULL,
  anon_id VARCHAR(16) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (business_id, week_start, anon_id, candidate_key)
);
