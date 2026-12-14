CREATE TABLE codi_delegations (
  id VARCHAR(36) PRIMARY KEY,
  owner_id BIGINT NOT NULL,
  academy_id BIGINT NOT NULL,
  conversation_id VARCHAR(36) NOT NULL,
  card_id VARCHAR(36) NOT NULL,
  assistant_slot INT NOT NULL,
  plan_summary VARCHAR(32) NOT NULL,
  sent_at TIMESTAMP(6) NOT NULL,
  state VARCHAR(12) NOT NULL,
  notified BOOLEAN NOT NULL DEFAULT FALSE,
  dismissed BOOLEAN NOT NULL DEFAULT FALSE,
  return_id VARCHAR(36),
  UNIQUE KEY uq_codi_delegation_return (owner_id, academy_id, return_id),
  INDEX ix_codi_delegation_room (owner_id, academy_id, conversation_id, sent_at),
  CHECK (assistant_slot BETWEEN 1 AND 5)
);
