-- 「비서들에게 묻기」의 대신 묻기 길(RELAY) 허용(2026-12-15 운영 실사용).
-- PR #1856이 에이닷올·톡톡박사·이음큐브를 코디 도우미가 대신 묻는 길(route=RELAY)을 코드에 넣었지만, V1231의 검사 조건은
-- HELPER·HANDOFF만 받아서 승인 카드를 누를 때마다 codi_ask_answers 저장이 막혔다(화면은 409 「업무 상태가 달라졌습니다」).
-- 검사 조건만 바꾼다. 기존 행은 HELPER·HANDOFF뿐이라 그대로 통과한다.
ALTER TABLE codi_ask_answers DROP CHECK ck_codi_ask_answer_route;
ALTER TABLE codi_ask_answers
  ADD CONSTRAINT ck_codi_ask_answer_route CHECK (route IN ('HELPER', 'HANDOFF', 'RELAY'));
