-- 코디 자동 압축 요약: 방마다 한 행. through_turn_id 이하의 대화를 요약했다.
-- 원문 대화(codi_agent_turns)는 지우지 않는다. 대화를 지우면(전체 또는 요약 범위의 날짜) 이 행도 물리 삭제한다.
CREATE TABLE codi_agent_compactions (
    room_id VARCHAR(36) PRIMARY KEY,
    through_turn_id BIGINT NOT NULL,
    summary MEDIUMTEXT NOT NULL,
    model VARCHAR(100) NULL,
    updated_at DATETIME(6) NOT NULL,
    FOREIGN KEY (room_id) REFERENCES codi_agent_rooms(id) ON DELETE CASCADE
);
