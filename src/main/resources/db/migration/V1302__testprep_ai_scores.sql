-- 토플 말하기·쓰기 AI 채점(원장 지시 2026-12-27): 응시의 문항마다 예상 점수 0~5와 첨삭 하나. 답안은 tp_attempt_answers 그대로 둔다.
CREATE TABLE tp_ai_scores (
  attempt_id BIGINT NOT NULL,
  question_id BIGINT NOT NULL,
  status VARCHAR(10) NOT NULL COMMENT 'PENDING(채점 중)·DONE(끝)·FAILED(실패)',
  score TINYINT NULL COMMENT '0~5, 끝났을 때만',
  heard_text TEXT NULL COMMENT '말하기: 녹음을 받아쓴 글',
  feedback_json TEXT NULL COMMENT '잘한 점·고칠 곳·다음 목표(JSON)',
  tries TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (attempt_id, question_id),
  CONSTRAINT fk_tp_ai_scores_attempt FOREIGN KEY (attempt_id) REFERENCES tp_attempts (attempt_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
