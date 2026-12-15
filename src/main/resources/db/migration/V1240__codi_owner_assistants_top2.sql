-- 코디 비서 고르기(원장 결정 2026-12-15): 고정 비서 6곳 + 원장이 켠 선택 비서 + 원장이 추가한 비서 중 일마다 가장 잘할 2곳에 함께 묻고,
-- 먼저 맞게 끝낸 답을 채택한다.
--
-- codi_owner_assistants: 원장마다 한 줄씩.
--   catalog_id가 있으면 비서 목록의 선택 비서(ChatGPT dots·Claude 듀엣·그록) 켜기/끄기 줄(enabled만 쓴다).
--   catalog_id가 없으면 원장이 직접 추가한 비서: 이름 + 닿는 길(reach ROOM_LINK = 비서방 전용 링크로 들어와 글을 남김,
--   APP = 코디 도우미가 휴대폰 앱을 열어 대신 묻고 답을 옮김) + 앱 패키지·앱 이름(선택) + 잘하는 일 한 줄(선택).
--   추가한 비서를 지우면 줄을 바로 지운다(물리 삭제). 그 비서에 물었던 지난 묻기 기록(codi_ask_answers)은 그대로 남는다.
--   비밀번호·연락처 같은 값은 담지 않는다(담을 칸이 없다).
CREATE TABLE codi_owner_assistants (
  id BIGINT NOT NULL AUTO_INCREMENT,
  owner_user_id BIGINT NOT NULL,
  catalog_id VARCHAR(40) NULL,
  name VARCHAR(20) NULL,
  reach VARCHAR(10) NULL,
  android_package VARCHAR(150) NULL,
  app_name VARCHAR(40) NULL,
  good_at VARCHAR(60) NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_codi_owner_assistants_catalog (owner_user_id, catalog_id),
  KEY idx_codi_owner_assistants_owner (owner_user_id)
);

-- 일마다 2곳에 묻기: pick='TOP2'면 먼저 맞게 끝낸 답(winner_assistant_id)이 나오는 즉시 종합하고, 다른 곳의 답도 기록한다.
ALTER TABLE codi_ask_runs
  ADD COLUMN pick VARCHAR(8) NULL,
  ADD COLUMN winner_assistant_id VARCHAR(40) NULL;

-- 답마다 코디가 쓴 토큰 수(코디 도우미의 휴대폰 작업 모델 호출 합). 지금 휴대폰 작업에는 토큰 세는 곳이 없어 NULL로 둔다(기록만 받을 칸).
ALTER TABLE codi_ask_answers
  ADD COLUMN codi_tokens INT NULL;
