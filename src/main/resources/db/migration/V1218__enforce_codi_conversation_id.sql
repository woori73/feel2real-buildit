-- 코디 「새 대화」 3/3: 대화 id를 필수로 두고, 턴 조회 인덱스와 대화별 압축 요약 기본키를 건다.
-- Entity(CodiAgentRoom·CodiAgentTurn·CodiAgentCompaction)를 이 단계와 함께 바꾼다.
ALTER TABLE codi_agent_turns MODIFY conversation_id VARCHAR(36) NOT NULL;
CREATE INDEX idx_codi_turn_conversation ON codi_agent_turns(room_id, conversation_id, id);

-- 방 FK(ON DELETE CASCADE)는 그대로 두고, FK가 쓰던 room_id 인덱스를 먼저 만든 뒤 기본키를 대화 id로 옮긴다.
ALTER TABLE codi_agent_compactions
    MODIFY conversation_id VARCHAR(36) NOT NULL,
    ADD KEY idx_codi_compaction_room (room_id),
    DROP PRIMARY KEY,
    ADD PRIMARY KEY (conversation_id);
