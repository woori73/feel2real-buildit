-- 회원용 코디 손(원장 승인 2026-12-22). 줄이 없거나 enabled=false면 꺼진 것이다. apps는 회원이 고른 앱 {패키지: 이름} JSON.
CREATE TABLE codi_member_phones (
    user_id BIGINT PRIMARY KEY,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    apps TEXT NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);
