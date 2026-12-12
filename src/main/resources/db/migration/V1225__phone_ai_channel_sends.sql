-- AI 비서 채널 자동 질문 기록(원장 결정 B안 2026-12-12): 미리 허용한 AI 비서 채널에 코디가 승인 없이 보낸 질문마다 한 줄.
-- 누가(user_id)·언제·어느 채널(앱 패키지·채널 이름)·글의 sha256과 길이. 원문은 개인정보 검사(학생 이름·연락처·점수)를
-- 통과한 질문만 담는다(비서방 전달용). 학생·학부모 개인정보는 담지 않는다.
CREATE TABLE phone_ai_channel_sends (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  run_id VARCHAR(36) NOT NULL,
  app_package VARCHAR(200) NOT NULL,
  channel_name VARCHAR(100) NOT NULL,
  text_sha256 CHAR(64) NOT NULL,
  text_length INT NOT NULL,
  question_text TEXT NULL,
  created_at DATETIME(6) NOT NULL,
  INDEX phone_ai_channel_send_user (user_id, created_at)
);
