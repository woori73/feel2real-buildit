-- 전화 비서(ElevenLabs 에이전트) 통화 종료 요약 카드. 발신 번호는 뒷 4자리만 저장한다.
CREATE TABLE codi_call_summaries (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  conversation_id VARCHAR(80) NOT NULL,
  academy_id BIGINT NOT NULL,
  caller_name VARCHAR(80) NULL,
  purpose VARCHAR(500) NULL,
  callback_time VARCHAR(120) NULL,
  summary VARCHAR(2000) NULL,
  caller_last4 VARCHAR(4) NULL,
  call_started_at DATETIME(6) NULL,
  duration_secs INT NULL,
  received_at DATETIME(6) NOT NULL,
  CONSTRAINT uk_codi_call_summaries_conversation UNIQUE (conversation_id),
  INDEX idx_codi_call_summaries_academy (academy_id, received_at)
);
