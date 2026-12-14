-- 코디 턴의 「기억했어요」 카드(자동 저장 기억 + [취소])를 턴과 함께 저장한다(2026-12-14 원장 실사용: 다른 앱에 갔다 오면 카드가 사라짐).
ALTER TABLE codi_agent_turns ADD COLUMN memory_cards JSON NULL;
