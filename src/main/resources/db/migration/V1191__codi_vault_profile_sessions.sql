-- 코디 금고 2: 「내 정보」(PROFILE)와 사이트 로그인 유지(SESSION). 값은 기존과 같이 AES-GCM 암호문만 둔다.
-- field: PROFILE 항목 칸(OWNER_NAME 등), site: SESSION 사이트 호스트, expires_at: 로그인 유지 만료 시각.
ALTER TABLE codi_vault_items
  ADD COLUMN field VARCHAR(32) NULL,
  ADD COLUMN site VARCHAR(100) NULL,
  ADD COLUMN expires_at DATETIME(6) NULL,
  ADD COLUMN updated_at DATETIME(6) NULL,
  ADD INDEX codi_vault_item_field (academy_id, kind, field),
  ADD INDEX codi_vault_item_site (academy_id, kind, site),
  ADD INDEX codi_vault_item_expiry (kind, expires_at);

-- 사이트별 로그인 유지 켜기/끄기(기본 켬)와 「다음부터 코디가 로그인할까요?」 한 번 묻기 상태. 값은 없다.
CREATE TABLE codi_vault_sites (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  academy_id BIGINT NOT NULL,
  site VARCHAR(100) NOT NULL,
  label VARCHAR(60) NOT NULL,
  keep_login BOOLEAN NOT NULL DEFAULT TRUE,
  offer_state VARCHAR(8) NULL,
  offered_at DATETIME(6) NULL,
  answered_at DATETIME(6) NULL,
  updated_at DATETIME(6) NOT NULL,
  UNIQUE KEY codi_vault_site_unique (academy_id, site)
);
