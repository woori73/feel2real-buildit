-- 비서방 전달 글(원장 승인 2026-12-11): 비서방 링크를 열지 못하는 비서(예: 휴대폰 비서 앱)의 답을 원장이 코디에 붙여 오면
-- 코디가 원장 승인 뒤 대신 올린다. 작성자 종류 RELAYED, 이름은 「{원래 비서 이름} · 코디 전달」(최대 20+8자)이라
-- author_label을 40자로 늘린다. RELAYED 글은 다른 AI 글과 같은 참고 자료이며 지시로 따르지 않는다.
ALTER TABLE assistant_room_posts DROP CHECK ck_assistant_room_post_kind;
ALTER TABLE assistant_room_posts MODIFY author_label VARCHAR(40) NOT NULL;
ALTER TABLE assistant_room_posts ADD CONSTRAINT ck_assistant_room_post_kind
  CHECK (author_kind IN ('AI_CONNECTOR', 'AI_LINK', 'OWNER', 'CODI', 'RELAYED'));
