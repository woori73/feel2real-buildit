-- 「코디 금고 화면 하나」에서 바깥 AI 연결마다 「마지막 사용」을 보이기 위한 열(2026-12-13).
-- 바깥 AI가 이 연결의 열쇠로 들어올 때 서버가 1분에 한 번만 고친다(McpOAuth.touch). NULL = 아직 안 씀.
-- expires_at = expires_at: TIMESTAMP 자동 갱신 설정인 DB에서도 만료 시각이 바뀌지 않게 같은 값을 명시한다.
-- nullable 열 추가라 기존 줄과 부딪히지 않는다(한 단계로 끝나는 변경).
ALTER TABLE mcp_grants ADD COLUMN last_used_at TIMESTAMP NULL;

-- 이미 쓴 연결은 지금까지의 도구 호출 기록(mcp_audit, 허용된 호출, 연결 끊기 기록 제외)에서 마지막 때를 채운다. 표를 한 번만 훑는다.
UPDATE mcp_grants g
  JOIN (SELECT grant_id, MAX(created_at) AS used_at FROM mcp_audit
        WHERE grant_id IS NOT NULL AND outcome = 'ALLOW'
          AND tool NOT IN ('oauth_revoke', 'oauth_revoke_all') GROUP BY grant_id) a ON a.grant_id = g.id
  SET g.last_used_at = a.used_at, g.expires_at = g.expires_at;
