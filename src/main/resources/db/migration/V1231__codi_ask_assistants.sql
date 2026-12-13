-- 코디 「비서들에게 묻기」(원장 지시 2026-12-13): 원장 질문 하나를 휴대폰의 비서 앱 여러 곳에 보내고, 비서방에 올라온 답을 모아
-- 코디가 종합 의견을 쓴다. 한 번 묻기 = codi_ask_runs 한 줄, 비서 한 곳 = codi_ask_answers 한 줄.
-- 보관: 통계 칸(시간·길이·채택·평가·분류)은 글 없이 계속 둔다. 글(question·summary_text·adoption_reason·note)은 1년 뒤
-- RetentionCleanup이 비운다(비서방 글 1년 규칙과 같음). 답 본문은 비서방 글에만 있고 이 표에는 없다.
-- 방을 지워도 통계는 남도록 room_id는 FK 없이 둔다(답 글 번호 answer_post_id도 FK 없음).
CREATE TABLE codi_ask_runs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  owner_user_id BIGINT NOT NULL,
  academy_id BIGINT NOT NULL,
  room_id BIGINT NULL,
  question_post_id BIGINT NULL,
  code VARCHAR(12) NOT NULL,
  request_id VARCHAR(36) NOT NULL,
  question VARCHAR(1000) NULL,
  category VARCHAR(24) NULL,
  status VARCHAR(12) NOT NULL,
  wait_seconds INT NOT NULL,
  cap_seconds INT NOT NULL,
  summary_text TEXT NULL,
  created_at DATETIME(6) NOT NULL,
  first_dispatch_at DATETIME(6) NULL,
  first_answer_at DATETIME(6) NULL,
  all_answered_at DATETIME(6) NULL,
  summary_started_at DATETIME(6) NULL,
  summary_done_at DATETIME(6) NULL,
  texts_cleared_at DATETIME(6) NULL,
  UNIQUE KEY uq_codi_ask_run_request (owner_user_id, request_id),
  UNIQUE KEY uq_codi_ask_run_code (owner_user_id, code),
  INDEX idx_codi_ask_run_owner (owner_user_id, created_at),
  INDEX idx_codi_ask_run_created (created_at),
  CONSTRAINT ck_codi_ask_run_status CHECK (status IN ('ASKING', 'SUMMARIZING', 'DONE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE codi_ask_answers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  run_id BIGINT NOT NULL,
  assistant_id VARCHAR(40) NOT NULL,
  assistant_name VARCHAR(40) NOT NULL,
  route VARCHAR(8) NOT NULL,
  state VARCHAR(12) NOT NULL,
  note VARCHAR(300) NULL,
  dispatch_started_at DATETIME(6) NULL,
  sent_at DATETIME(6) NULL,
  answer_post_id BIGINT NULL,
  answered_at DATETIME(6) NULL,
  answer_seconds INT NULL,
  answer_length INT NULL,
  adoption VARCHAR(10) NULL,
  adoption_reason VARCHAR(200) NULL,
  rating VARCHAR(4) NULL,
  late_noticed BOOLEAN NOT NULL DEFAULT FALSE,
  UNIQUE KEY uq_codi_ask_answer (run_id, assistant_id),
  INDEX idx_codi_ask_answer_assistant (assistant_id),
  CONSTRAINT fk_codi_ask_answer_run FOREIGN KEY (run_id) REFERENCES codi_ask_runs (id) ON DELETE CASCADE,
  CONSTRAINT ck_codi_ask_answer_route CHECK (route IN ('HELPER', 'HANDOFF')),
  CONSTRAINT ck_codi_ask_answer_state CHECK (state IN ('WAITING', 'SENDING', 'SENT', 'HANDOFF', 'STOPPED', 'ANSWERED', 'TIMEOUT')),
  CONSTRAINT ck_codi_ask_answer_adoption CHECK (adoption IS NULL OR adoption IN ('ADOPTED', 'PARTIAL', 'NOT_USED')),
  CONSTRAINT ck_codi_ask_answer_rating CHECK (rating IS NULL OR rating IN ('UP', 'DOWN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
