-- 코디 손이 막힌 기록 → 요령 → 다시 시험(원장 2026-12-31 「코디 손에 실패 기록 방식 붙이기」).
-- 화면 글·사진·넣은 글·주소는 담지 않는다. 사람 이름이 보이는 앱(대화·연락처·메일)의 단추 이름도 비워 둔다.
CREATE TABLE phone_slips (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  app_package VARCHAR(200) NOT NULL,
  action VARCHAR(30) NOT NULL,
  outcome VARCHAR(60) NOT NULL,
  target VARCHAR(40) NOT NULL,
  seen_on DATE NOT NULL,
  times INT NOT NULL DEFAULT 1,
  last_at DATETIME(6) NOT NULL,
  UNIQUE KEY phone_slip_day (user_id, app_package, action, outcome, target, seen_on),
  KEY phone_slip_recent (user_id, seen_on)
);

CREATE TABLE phone_rules (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  app_package VARCHAR(200) NOT NULL,
  rule_text VARCHAR(300) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  KEY phone_rule_owner (user_id, app_package)
);

CREATE TABLE phone_checks (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  name VARCHAR(80) NOT NULL,
  steps_json TEXT NOT NULL,
  expect_text VARCHAR(100) NOT NULL,
  last_ok BOOLEAN NULL,
  last_stop VARCHAR(60) NULL,
  ok_count INT NOT NULL DEFAULT 0,
  fail_count INT NOT NULL DEFAULT 0,
  last_ran_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  UNIQUE KEY phone_check_name (user_id, name)
);
