-- 코디 「휴대폰 알아보기」(원장 2026-12-18): 사용자가 동의해 알아본 이 휴대폰의 기종·OS·설치 앱 이름과 Galaxy AI 기능 목록.
-- 사용자당 최신 한 벌. 값은 암호문(AES-GCM, 사용자 id를 추가 인증 데이터로)만 둔다. 사용자 본인만 읽고 지운다(물리 삭제).
CREATE TABLE codi_phone_surveys (
    user_id BIGINT PRIMARY KEY,
    survey_enc MEDIUMBLOB NOT NULL,
    galaxy_ai_enc BLOB NULL,
    collected_at DATETIME(6) NOT NULL,
    galaxy_ai_at DATETIME(6) NULL,
    FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);
