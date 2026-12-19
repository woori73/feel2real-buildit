-- 코디 손 학습 기록(원장 승인 2026-12-19 「지금은 기록을 많이 남겨서 1월에 학습」).
-- 걸음마다 목표·두뇌가 본 화면 글(전화번호·메일 가림)·고른 동작·눈 모델을 남긴다. 결과는 phone_portal_events(run_id)로 잇는다.
-- 쓸 때 같은 사용자의 120일 지난 줄을 지운다.
CREATE TABLE phone_train_steps (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  run_id VARCHAR(36) NOT NULL,
  step INT NOT NULL,
  goal TEXT NOT NULL,
  observation MEDIUMTEXT NOT NULL,
  tool VARCHAR(40) NOT NULL,
  args_json TEXT NOT NULL,
  eye VARCHAR(16) NULL,
  created_at DATETIME(6) NOT NULL,
  INDEX phone_train_step_run (run_id, step),
  INDEX phone_train_step_user (user_id, created_at)
);
