-- 코디 금고 3: 승인 한 번 + 로그인 뒤 한 번 묻기(작업 끝 삭제) + 사이트별 목적 제한.
-- site_code: 원장이 저장한 비밀번호·인증서·카드가 어느 사이트 묶음용인지(HOMETAX / CARDSALES / CARD_발급사 / ETC). 값 아님.
ALTER TABLE codi_vault_items
  ADD COLUMN site_code VARCHAR(24) NULL;

-- last_job_id: 이 사이트 로그인 상태를 저장한 작업(작업이 끝나면 비움). drop_job_id: 「아니요」라 이 작업이 끝나면 지울 작업.
ALTER TABLE codi_vault_sites
  ADD COLUMN last_job_id VARCHAR(36) NULL,
  ADD COLUMN drop_job_id VARCHAR(36) NULL,
  ADD INDEX codi_vault_site_drop (drop_job_id, answered_at);

-- 학원 PC가 인증서·홈택스·카드사 값을 꺼내기 전 원장 승인. PENDING은 15분 뒤 EXPIRED.
-- 같은 날(KST) 같은 site에 원장이 승인한 기록이 있으면 자동 승인(auto_approved=TRUE)으로 남긴다. 값은 없다.
CREATE TABLE codi_vault_approvals (
  id VARCHAR(36) PRIMARY KEY,
  academy_id BIGINT NOT NULL,
  item_id VARCHAR(36) NULL,
  site VARCHAR(24) NOT NULL,
  purpose VARCHAR(40) NOT NULL,
  job_id VARCHAR(36) NULL,
  status VARCHAR(8) NOT NULL,
  auto_approved BOOLEAN NOT NULL DEFAULT FALSE,
  question VARCHAR(120) NOT NULL,
  requested_by VARCHAR(80) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  decided_at DATETIME(6) NULL,
  decided_by VARCHAR(80) NULL,
  INDEX codi_vault_approval_status (academy_id, status, created_at),
  INDEX codi_vault_approval_site (academy_id, site, status, decided_at),
  INDEX codi_vault_approval_expiry (status, expires_at)
);
