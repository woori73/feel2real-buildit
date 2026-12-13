-- 기록 보관 기간(원장 승인 2026-12-13): 비서방 글 1년, 휴대폰 동작 기록·허용 AI 채널 질문 90일.
-- 한 시간마다 RetentionCleanup이 created_at<기준 시각인 줄을 나눠 지운다. 기존 인덱스는 room_id·user_id가 앞이라
-- 전체 표를 created_at으로 고르는 삭제가 표 전체를 훑으므로 created_at 인덱스를 더한다.
-- (V1227·V1228은 병렬 PR이 쓸 수 있어 비워 둔다.)
CREATE INDEX idx_assistant_room_post_created ON assistant_room_posts (created_at);
CREATE INDEX idx_phone_portal_event_created ON phone_portal_events (created_at);
CREATE INDEX idx_phone_ai_channel_send_created ON phone_ai_channel_sends (created_at);
