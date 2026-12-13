-- 휴대폰 사용법 기억(원장 2026-12-13 「한 번 해 준 설정은 기억한다」).
-- 코디가 휴대폰 자체 비서(빅스비 등)에게 물어 배운 사용법 한 건 = 사용자(user_id)·기기(device_key: 기기 모델, 모르면 비서 계열)·기능(feature_key) 한 줄.
-- 다음에 같은 기능을 하면 비서에게 다시 묻지 않고 이 줄을 쓴다(마지막 결과가 실패면 다시 묻는다).
-- 휴대폰 사용법 질문·답만 담는다. 질문은 개인정보 검사(연락처·점수·학생 이름)를 통과한 것만 오고, 학생·학부모 개인정보는 담지 않는다.
-- (V1228은 다른 작업 브랜치가 쓸 수 있어 비워 둔다.)
CREATE TABLE phone_howtos (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  device_key VARCHAR(80) NOT NULL,
  feature_key VARCHAR(100) NOT NULL,
  question VARCHAR(200) NOT NULL,
  steps_text TEXT NULL,
  answer_text TEXT NULL,
  source VARCHAR(20) NOT NULL,
  last_success BOOLEAN NULL,
  success_count INT NOT NULL DEFAULT 0,
  fail_count INT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  UNIQUE KEY phone_howto_owner_feature (user_id, device_key, feature_key)
);
