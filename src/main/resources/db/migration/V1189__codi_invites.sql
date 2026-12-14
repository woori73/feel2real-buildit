-- 코디 초대 2단계: 원장 계정마다 나만의 초대 코드(/i/{code})와 「누가 데려왔는지」 기록.
-- 기록에는 계정 id와 시각만 둔다(전화번호·이름 없음). 한 계정은 한 번만 귀속된다.
CREATE TABLE codi_invite_codes (
  user_id BIGINT PRIMARY KEY,
  code VARCHAR(16) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  UNIQUE KEY codi_invite_code_unique (code)
);

CREATE TABLE codi_invite_joins (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  inviter_user_id BIGINT NOT NULL,
  invitee_user_id BIGINT NOT NULL,
  joined_at DATETIME(6) NOT NULL,
  UNIQUE KEY codi_invite_join_invitee (invitee_user_id),
  INDEX codi_invite_join_inviter (inviter_user_id)
);
