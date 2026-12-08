-- 코디 연락처 맞추기: 원장·강사가 「연락처로 나를 찾을 수 있게 하기」를 켠 계정만 맞추기 대상이 된다(기본 꺼짐).
ALTER TABLE users ADD COLUMN codi_contact_discoverable TINYINT(1) NOT NULL DEFAULT 0;
