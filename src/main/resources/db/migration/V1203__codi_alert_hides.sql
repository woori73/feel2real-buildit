-- 코디 「먼저 알리기」 카드 숨김. 알림 내용은 저장하지 않고 숨긴 키와 날짜만 둔다.
-- scope=DAY: 그날(한국 날짜)만 숨김(「다음에」), scope=KIND: 그 종류를 계속 숨김(「다시 보지 않기」).
CREATE TABLE codi_alert_hides (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  owner_id BIGINT NOT NULL,
  academy_id BIGINT NOT NULL,
  scope VARCHAR(8) NOT NULL,
  hide_key VARCHAR(64) NOT NULL,
  hidden_on DATE NOT NULL,
  UNIQUE KEY uq_codi_alert_hide (owner_id, academy_id, scope, hide_key),
  CHECK (scope IN ('DAY', 'KIND'))
);
