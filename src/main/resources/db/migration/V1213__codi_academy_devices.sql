-- 학원 기기(원장 지시 2026-12-11): 카드단말기·인터넷·인터넷전화·프린터·컴퓨터·로봇청소기 등을 코디가 기억한다.
-- 학원(academy_id) 단위. 코디 기억 카드(codi_person_memories)는 대상+메모 한 칸이라 칸별 출처·A/S 번호를 담기 어려워 표를 따로 둔다.
-- 비밀값(공유기 관리자 암호·단말기 PIN)은 저장하지 않는다 — 코디 금고 항목 이름(vault_item_name)만 둔다.
-- attachment_ids: 코디 자료함(codi_inbox_items) id JSON 배열. sources: 칸별 출처 JSON 배열(누가·언제·비서방 글 번호).
-- 삭제는 코디 기억과 같이 물리 삭제한다.
CREATE TABLE codi_academy_devices (
  id VARCHAR(36) PRIMARY KEY,
  academy_id BIGINT NOT NULL,
  name VARCHAR(60) NOT NULL,
  kind VARCHAR(30) NOT NULL DEFAULT '',
  maker_model VARCHAR(100) NOT NULL DEFAULT '',
  location VARCHAR(60) NOT NULL DEFAULT '',
  installed_on DATE NULL,
  warranty_until DATE NULL,
  service_contact VARCHAR(200) NOT NULL DEFAULT '',
  contract_note VARCHAR(1000) NOT NULL DEFAULT '',
  usage_note VARCHAR(2000) NOT NULL DEFAULT '',
  troubleshooting_note TEXT NOT NULL,
  vault_item_name VARCHAR(60) NOT NULL DEFAULT '',
  attachment_ids VARCHAR(400) NOT NULL DEFAULT '[]',
  sources TEXT NOT NULL,
  created_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  INDEX idx_codi_device_academy (academy_id, name)
);
