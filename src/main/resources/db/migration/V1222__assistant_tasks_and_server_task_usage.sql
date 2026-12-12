-- 비서방 맡긴 일: 비서방에 올린 일 하나와 상태(REQUESTED·IN_PROGRESS·DONE·FAILED·TIMED_OUT).
-- 맡긴 글에 답글(reply_to)이나 「#작업-코드」를 적은 비서 글이 오면 DONE. 원장 계정 단위, 방을 지우면 함께 지운다.
CREATE TABLE assistant_tasks (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  owner_user_id BIGINT NOT NULL,
  room_id BIGINT NOT NULL,
  task_post_id BIGINT NOT NULL,
  code VARCHAR(12) NOT NULL,
  assignee VARCHAR(20) NOT NULL,
  instruction VARCHAR(1000) NOT NULL,
  expected_output VARCHAR(12) NOT NULL,
  status VARCHAR(12) NOT NULL,
  result_post_id BIGINT NULL,
  request_id VARCHAR(36) NOT NULL,
  due_at DATETIME(6) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  UNIQUE KEY uq_assistant_task_request (owner_user_id, request_id),
  UNIQUE KEY uq_assistant_task_code (owner_user_id, code),
  INDEX idx_assistant_task_owner (owner_user_id, status, updated_at),
  INDEX idx_assistant_task_room (room_id, status),
  CONSTRAINT fk_assistant_task_room FOREIGN KEY (room_id) REFERENCES assistant_rooms(id) ON DELETE CASCADE,
  CONSTRAINT ck_assistant_task_status CHECK (status IN ('REQUESTED', 'IN_PROGRESS', 'DONE', 'FAILED', 'TIMED_OUT')),
  CONSTRAINT ck_assistant_task_output CHECK (expected_output IN ('TEXT', 'FILE', 'LEDGER_FILE'))
);

-- 서버 작업(coord_jobs kind=SERVER_TASK)별 모델 사용량과 원화 추정 금액. 작업 하나에 한 줄.
-- server-worker.billing.enabled=false 동안은 표시만 하고 청구하지 않는다.
CREATE TABLE server_task_usage (
  job_id CHAR(36) NOT NULL,
  user_id BIGINT NOT NULL,
  input_tokens BIGINT NOT NULL DEFAULT 0,
  output_tokens BIGINT NOT NULL DEFAULT 0,
  cache_read_tokens BIGINT NOT NULL DEFAULT 0,
  cache_write_tokens BIGINT NOT NULL DEFAULT 0,
  steps INT NOT NULL DEFAULT 0,
  cost_krw DECIMAL(12, 2) NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (job_id),
  INDEX idx_server_task_usage_user (user_id, created_at),
  CONSTRAINT fk_server_task_usage_job FOREIGN KEY (job_id) REFERENCES coord_jobs (job_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
