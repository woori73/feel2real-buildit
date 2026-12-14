-- 「열쇠 한곳」(원장 결정 2026-12-11): 서버가 쓰는 API 열쇠·비밀값을 코디 금고 키(CODI_VAULT_KEY, AES-256-GCM)로 봉인해 한곳에 둔다.
-- 값은 암호문만 저장한다. cipher_text가 NULL이면 「지움」(서버 환경변수로 돌아감) — 마지막 바꾼 날은 남긴다.
CREATE TABLE service_keys (
  key_name VARCHAR(64) PRIMARY KEY,
  key_version INT NOT NULL,
  cipher_text TEXT NULL,
  updated_by BIGINT NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  github_synced_at DATETIME(6) NULL,
  github_status VARCHAR(200) NULL
);
