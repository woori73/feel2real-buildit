-- 내 폰 연결(원장 결정 2026-12-12): 사용자가 자기 휴대폰에 공개 오픈소스 앱(Mobilerun Portal)을 깔고
-- 「Reverse Connection」으로 서버에 접속하게 한다. 코디 앱 자체는 접근성 권한을 쓰지 않는다.
-- 모든 행은 사용자(user_id) 단위다. 다른 사용자의 휴대폰에는 닿을 수 없다.

-- 사용자마다 휴대폰 한 대. 연결 열쇠는 발급 때 한 번만 보여 주고 sha256만 둔다. 「연결 끊기」는 token_hash를 비우고 revoked_at을 찍는다.
CREATE TABLE phone_portal_devices (
  user_id BIGINT PRIMARY KEY,
  token_hash CHAR(64) NULL UNIQUE,
  token_hint VARCHAR(8) NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  consented_at DATETIME(6) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  revoked_at DATETIME(6) NULL,
  last_seen_at DATETIME(6) NULL
);

-- 휴대폰 동작 기록. 화면 글은 담지 않고 동작 종류·결과만 남긴다.
CREATE TABLE phone_portal_events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  run_id VARCHAR(36) NOT NULL,
  step INT NOT NULL,
  action VARCHAR(40) NOT NULL,
  outcome VARCHAR(40) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  INDEX phone_portal_event_user (user_id, created_at)
);

-- 가린 화면 사진(비밀번호 칸·상단 알림줄을 검게 칠한 JPEG). 본인만 열고 24시간 뒤 지운다.
CREATE TABLE phone_portal_screens (
  id VARCHAR(36) PRIMARY KEY,
  user_id BIGINT NOT NULL,
  run_id VARCHAR(36) NOT NULL,
  image MEDIUMBLOB NOT NULL,
  created_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  INDEX phone_portal_screen_user (user_id),
  INDEX phone_portal_screen_expiry (expires_at)
);

-- 관리자 전체 스위치(한 줄). 끄면 모든 사용자의 휴대폰 연결과 휴대폰 작업이 멈춘다.
CREATE TABLE phone_portal_switch (
  id TINYINT PRIMARY KEY,
  enabled BOOLEAN NOT NULL,
  updated_by BIGINT NULL,
  updated_at DATETIME(6) NOT NULL
);
INSERT INTO phone_portal_switch(id, enabled, updated_by, updated_at) VALUES (1, TRUE, NULL, CURRENT_TIMESTAMP(6));
