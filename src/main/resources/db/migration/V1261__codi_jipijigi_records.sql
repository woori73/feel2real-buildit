-- 뮤즈·제미나이 등 연결한 비서가 지피지기에서 찾은 질문과 해결 결과(원장 지시 2026-12-23). 회원은 「코디 고치기」에 동의한 경우만 쌓고, 동의를 거두면 지운다.
CREATE TABLE codi_jipijigi_records (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    assistant VARCHAR(80) NOT NULL,
    kind VARCHAR(10) NOT NULL,
    question VARCHAR(400) NOT NULL,
    knowledge_ids VARCHAR(200) NOT NULL,
    outcome VARCHAR(10) NULL,
    note VARCHAR(1200) NULL,
    created_at DATETIME(6) NOT NULL,
    INDEX idx_codi_jipijigi_records_user (user_id),
    INDEX idx_codi_jipijigi_records_created (created_at),
    FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);
