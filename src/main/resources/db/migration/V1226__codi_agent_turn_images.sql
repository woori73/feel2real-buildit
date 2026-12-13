-- 코디 대화의 최근 사진(원장 실사용 2026-12-13: 사진을 보낸 다음 턴에 「방금 사진 다시 확인해 줘」가 사진 없이 가서 지어낸 답).
-- 모델에 보낸 크기로 줄인 사진만, 방(원장+업무 공간)마다 가장 최근 3장까지 둔다. 새 사진이 오면 오래된 것은 바로 물리 삭제한다.
-- 턴을 지우면 그 턴의 사진도 함께 지워진다(FK CASCADE). 원본 파일·파일 이름은 두지 않는다.
CREATE TABLE codi_agent_turn_images (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    room_id VARCHAR(36) NOT NULL,
    turn_id BIGINT NOT NULL,
    position INT NOT NULL,
    media_type VARCHAR(32) NOT NULL,
    bytes MEDIUMBLOB NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uq_codi_turn_image (turn_id, position),
    KEY idx_codi_turn_image_room (room_id, turn_id),
    CONSTRAINT fk_codi_turn_image_turn FOREIGN KEY (turn_id) REFERENCES codi_agent_turns(id) ON DELETE CASCADE
);
