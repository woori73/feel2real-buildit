-- 카페 감사회원 사용 기록 이용 동의(원장 지시 2026-12-22). 답할 때마다 한 줄씩 쌓고, 가장 최근 줄이 지금 상태다(바꾼 이력이 증빙).
CREATE TABLE codi_member_consents (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    notice_version INT NOT NULL,
    improve_ok BOOLEAN NOT NULL,
    report_ok BOOLEAN NOT NULL,
    train_ok BOOLEAN NOT NULL,
    answered_at DATETIME(6) NOT NULL,
    INDEX idx_codi_member_consents_user (user_id, id),
    FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);
