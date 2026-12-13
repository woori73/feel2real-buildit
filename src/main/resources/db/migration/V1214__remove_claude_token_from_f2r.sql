-- F2R은 Claude 구독 토큰(CLAUDE_CODE_OAUTH_TOKEN, `claude setup-token`)을 받거나 보관·백업·전달하지 않는다(원장 결정 2026-12-11, 정책 준수).
-- 원장이 GitHub 작업자 저장소 secret에 직접 넣는다. 이 마이그레이션은 F2R DB에 남은 그 토큰을 물리적으로 지운다.

-- 1) 예전에 F2R이 작업자 저장소 secret을 넣은 마지막 시각만 남긴다(값 없음). 부팅 뒤 정리기(CodiWorkerLegacySecretCleanup)가
--    GitHub secret의 변경 시각과 비교해 「F2R이 넣은 값이 그대로일 때만」 지우고, 알 수 없으면 원장에게 한 줄만 보인다.
CREATE TABLE codi_worker_legacy_claude_secret (
  id            TINYINT       NOT NULL PRIMARY KEY,   -- 늘 1
  f2r_synced_at DATETIME      NOT NULL,               -- F2R이 마지막으로 secret을 넣은 시각(KST)
  state         VARCHAR(20)   NOT NULL,               -- PENDING / DELETED / OWNER_KEPT / ABSENT / UNKNOWN
  note          VARCHAR(300)  NULL,                   -- 원장에게 보일 한 줄(값·토큰 없음)
  checked_at    DATETIME      NULL
);

INSERT INTO codi_worker_legacy_claude_secret (id, f2r_synced_at, state)
SELECT 1, MAX(t), 'PENDING' FROM (
  SELECT secret_synced_at AS t FROM codi_worker_connections WHERE secret_synced_at IS NOT NULL
  UNION ALL
  SELECT github_synced_at AS t FROM service_keys WHERE key_name = 'CLAUDE_CODE_OAUTH_TOKEN' AND github_synced_at IS NOT NULL
) synced
HAVING MAX(t) IS NOT NULL;

-- 2) 「열쇠 한곳」의 Claude 토큰 줄을 지운다(암호문 포함).
DELETE FROM service_keys WHERE key_name = 'CLAUDE_CODE_OAUTH_TOKEN';

-- 3) 「자동 제작 연결」의 Claude 토큰 칸과 secret 동기화 시각을 없앤다(GitHub 호출 토큰은 그대로).
ALTER TABLE codi_worker_connections DROP COLUMN claude_token_sealed;
ALTER TABLE codi_worker_connections DROP COLUMN secret_synced_at;
