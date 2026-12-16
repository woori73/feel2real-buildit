-- 코디 스크랩: 원장이 「이거 기억해 둬」라고 한 화면(인스타·스레드·유튜브 등)의 캡처와 요약(원장 2026-12-16).
-- academy_id 0 = 개인 코디(학원 없음)라 학원 외래키는 두지 않는다.
CREATE TABLE codi_scraps (
    id VARCHAR(36) PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    academy_id BIGINT NOT NULL,
    source_app VARCHAR(120) NULL,
    title VARCHAR(200) NOT NULL,
    summary TEXT NOT NULL,
    has_image BOOLEAN NOT NULL,
    created_at DATETIME(6) NOT NULL,
    KEY ix_codi_scraps_owner (owner_id, academy_id, created_at),
    FOREIGN KEY (owner_id) REFERENCES users(user_id) ON DELETE CASCADE
);

CREATE TABLE codi_scrap_images (
    scrap_id VARCHAR(36) PRIMARY KEY,
    jpeg MEDIUMBLOB NOT NULL,
    FOREIGN KEY (scrap_id) REFERENCES codi_scraps(id) ON DELETE CASCADE
);
