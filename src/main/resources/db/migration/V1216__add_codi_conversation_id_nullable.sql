-- 코디 「새 대화」(원장 결정 2026-12-11) 1/3: 대화 id 컬럼을 nullable로 추가한다(WORKFLOW §4 3단계).
-- 방(codi_agent_rooms)은 원장+업무 공간마다 그대로 하나다(OAuth 동의·답 만드는 차례 잠금). 대화는 턴의 conversation_id로 나눈다.
-- 예전 대화의 id는 방 id다(지금까지 화면이 받던 conversationId와 같다).

-- 지금 대화. NULL이면 예전 대화(방 id). 「새 대화」 뒤 첫 요청이나 지난 대화에서 보낸 요청이 이 값을 바꾼다. 이 컬럼은 NULL을 계속 허용한다.
ALTER TABLE codi_agent_rooms ADD COLUMN conversation_id VARCHAR(36) NULL;

-- 턴이 속한 대화(V1217에서 채우고 V1218에서 NOT NULL).
ALTER TABLE codi_agent_turns ADD COLUMN conversation_id VARCHAR(36) NULL;

-- 자동 압축 요약도 대화마다 한 행으로 바꾼다(V1217에서 채우고 V1218에서 기본키).
ALTER TABLE codi_agent_compactions ADD COLUMN conversation_id VARCHAR(36) NULL;
