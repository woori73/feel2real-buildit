-- 코디 「새 대화」 2/3: 기존 턴과 압축 요약은 모두 예전 대화(방 id)에 속한다.
UPDATE codi_agent_turns SET conversation_id = room_id WHERE conversation_id IS NULL;
UPDATE codi_agent_compactions SET conversation_id = room_id WHERE conversation_id IS NULL;
