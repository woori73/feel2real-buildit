-- Muse(Meta AI) 사용자 지정 커넥터용 고정 공개 클라이언트(비밀값 없음, PKCE 필수). V1180(f2r-codi-agent)과 같은 방식.
INSERT INTO mcp_clients(id,name,redirect_uris)
VALUES ('f2r-meta-ai','Muse (Meta AI)','["https://agent.meta.ai/api/hatch/oauth/callback"]');
