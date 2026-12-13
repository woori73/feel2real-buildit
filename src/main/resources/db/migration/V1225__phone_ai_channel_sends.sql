-- AI 비서 채널(원장 결정 B안 2026-12-12, 허용 목록은 코디 설정 화면에서 원장이 직접 고침 2026-12-13).

-- 원장이 허용한 AI 비서 채널: 이 원장(user_id)·학원(academy_id)의 휴대폰 손은 여기 있는 채널에만 질문을 승인 없이 보낸다.
-- 앱 패키지와 대화방 위에 보이는 채널 이름이 둘 다 같아야 한다. 삭제는 행을 지운다(물리 삭제). 비어 있으면 모든 보내기가 승인.
CREATE TABLE phone_ai_channels (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  academy_id BIGINT NOT NULL,
  app_package VARCHAR(200) NOT NULL,
  channel_name VARCHAR(60) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  UNIQUE KEY phone_ai_channel_owner_entry (user_id, academy_id, app_package, channel_name)
);

-- 자동 질문 기록: 승인 없이 보낸 질문마다 한 줄. 누가(user_id)·언제·어느 채널(앱 패키지·채널 이름)·글의 sha256과 길이.
-- 원문은 개인정보 검사(학생 이름·연락처·점수)를 통과한 질문만 담는다(비서방 전달용). 학생·학부모 개인정보는 담지 않는다.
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
