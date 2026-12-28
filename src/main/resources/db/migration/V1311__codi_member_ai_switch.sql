-- 소상공인 앱(회원 앱)의 AI 사용을 여는 시각 한 줄(원장 지시 2026-12-28 「지금은 막아두기」, 「29일 오후 7시부터 사용가능으로」).
-- opens_at은 UTC. 2026-12-29 10:00 = 한국 시간 오후 7시. 비어 있으면 닫힘.
CREATE TABLE codi_member_ai_switch (
  id TINYINT PRIMARY KEY,
  opens_at DATETIME(6) NULL,
  updated_by BIGINT NULL,
  updated_at DATETIME(6) NOT NULL
);
INSERT INTO codi_member_ai_switch(id, opens_at, updated_by, updated_at) VALUES (1, '2026-12-29 10:00:00', NULL, CURRENT_TIMESTAMP(6));
