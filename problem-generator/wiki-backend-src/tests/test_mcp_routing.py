import logging

from starlette.applications import Starlette
from starlette.responses import JSONResponse
from starlette.routing import Route
from starlette.testclient import TestClient

from backend.mcp_server import McpEndpointMiddleware, _BearerAuthMiddleware
from backend import workspace as wiki_workspace


async def _mcp_endpoint(request):
    active = wiki_workspace.current_workspace()
    return JSONResponse({'path': request.scope['path'], 'workspace_id': active.workspace_id if active else None})


async def _wiki_endpoint(_request):
    return JSONResponse({'wiki': True})


def _test_app(api_key: str = 'test-key') -> TestClient:
    mcp_app = Starlette(routes=[Route('/', _mcp_endpoint, methods=['POST'])])
    authenticated_mcp_app = _BearerAuthMiddleware(mcp_app, api_key)
    wiki_app = Starlette(routes=[Route('/api/health', _wiki_endpoint)])
    wiki_app.add_middleware(
        McpEndpointMiddleware,
        mcp_app=authenticated_mcp_app,
        workspace=wiki_workspace.legacy_workspace('/tmp/test-legacy.db'),
    )
    return TestClient(wiki_app, follow_redirects=False)


def test_mcp_paths_are_handled_directly_with_the_same_authentication():
    client = _test_app()

    for path in ('/api/mcp', '/api/mcp/'):
        response = client.post(path, headers={'Authorization': 'Bearer test-key'})

        assert response.status_code == 200
        assert response.history == []
        assert response.json() == {'path': '/', 'workspace_id': 'legacy'}


def test_mcp_paths_both_reject_invalid_bearer_token():
    client = _test_app()

    for path in ('/api/mcp', '/api/mcp/'):
        response = client.post(path, headers={'Authorization': 'Bearer wrong-key'})

        assert response.status_code == 401
        assert response.history == []
        assert response.json() == {'error': 'unauthorized'}


def test_mcp_paths_accept_x_api_key_when_authorization_is_absent():
    client = _test_app()

    for path in ('/api/mcp', '/api/mcp/'):
        response = client.post(path, headers={'X-Api-Key': 'test-key'})

        assert response.status_code == 200
        assert response.json() == {'path': '/', 'workspace_id': 'legacy'}


def test_principal_less_api_key_mcp_request_uses_explicit_legacy_workspace():
    response = _test_app().post('/api/mcp', headers={'X-Api-Key': 'test-key'})

    assert response.status_code == 200
    assert response.json()['workspace_id'] == wiki_workspace.LEGACY_WORKSPACE_ID
    assert wiki_workspace.current_workspace() is None


def test_mcp_paths_reject_wrong_x_api_key_with_no_authorization():
    client = _test_app()

    for path in ('/api/mcp', '/api/mcp/'):
        response = client.post(path, headers={'X-Api-Key': 'wrong-key'})

        assert response.status_code == 401
        assert response.json() == {'error': 'unauthorized'}


def test_mcp_paths_reject_missing_authorization_and_x_api_key():
    client = _test_app()

    for path in ('/api/mcp', '/api/mcp/'):
        response = client.post(path)

        assert response.status_code == 401
        assert response.json() == {'error': 'unauthorized'}


def test_mcp_paths_accept_valid_bearer_even_with_wrong_x_api_key_present():
    client = _test_app()

    response = client.post(
        '/api/mcp', headers={'Authorization': 'Bearer test-key', 'X-Api-Key': 'wrong-key'})

    assert response.status_code == 200


def test_mcp_paths_accept_valid_x_api_key_even_with_wrong_bearer_present():
    client = _test_app()

    response = client.post(
        '/api/mcp', headers={'Authorization': 'Bearer wrong-key', 'X-Api-Key': 'test-key'})

    assert response.status_code == 200


def test_mcp_401_logs_only_safe_bearer_diagnostics(caplog):
    secret_token = 'never-log-this-secret-token'

    with caplog.at_level(logging.WARNING, logger='backend.mcp_server'):
        response = _test_app(api_key='expected-key').post(
            '/api/mcp', headers={'Authorization': f' Bearer {secret_token} '})

    assert response.status_code == 401
    assert len(caplog.records) == 1
    message = caplog.records[0].getMessage()
    assert 'authorization_present=True' in message
    assert 'authorization_header_count=1' in message
    assert 'bearer_prefix_present=False' in message
    assert 'received_token_length=0' in message
    assert 'expected_token_length=12' in message
    assert 'compare_digest_match=False' in message
    assert 'header_outer_whitespace=True' in message
    assert 'token_outer_whitespace=False' in message
    assert secret_token not in message
    assert 'Authorization' not in message


def test_mcp_401_logs_bearer_token_length_and_whitespace_without_value(caplog):
    secret_token = 'wrong-secret '

    with caplog.at_level(logging.WARNING, logger='backend.mcp_server'):
        response = _test_app(api_key='expected-key').post(
            '/api/mcp/', headers={'Authorization': f'Bearer {secret_token}'})

    assert response.status_code == 401
    message = caplog.records[0].getMessage()
    assert 'authorization_present=True' in message
    assert 'authorization_header_count=1' in message
    assert 'bearer_prefix_present=True' in message
    assert f'received_token_length={len(secret_token)}' in message
    assert 'expected_token_length=12' in message
    assert 'compare_digest_match=False' in message
    assert 'header_outer_whitespace=True' in message
    assert 'token_outer_whitespace=True' in message
    assert secret_token.strip() not in message


def test_mcp_401_logs_missing_authorization_header_safely(caplog):
    with caplog.at_level(logging.WARNING, logger='backend.mcp_server'):
        response = _test_app(api_key='expected-key').post('/api/mcp')

    assert response.status_code == 401
    message = caplog.records[0].getMessage()
    assert 'authorization_present=False' in message
    assert 'authorization_header_count=0' in message
    assert 'bearer_prefix_present=False' in message
    assert 'received_token_length=0' in message
    assert 'expected_token_length=12' in message
    assert 'compare_digest_match=False' in message
    assert 'header_outer_whitespace=False' in message
    assert 'token_outer_whitespace=False' in message


def test_mcp_paths_both_fail_closed_when_api_key_is_not_configured():
    client = _test_app(api_key='')

    for path in ('/api/mcp', '/api/mcp/'):
        response = client.post(path, headers={'Authorization': 'Bearer anything'})

        assert response.status_code == 503
        assert response.history == []


def test_non_mcp_wiki_api_is_unchanged():
    response = _test_app().get('/api/health')

    assert response.status_code == 200
    assert response.json() == {'wiki': True}


def _worker_headers(secret: str, *, issued_at: int, user_id: str = '1', login_id: str = 'owner', role: str = 'ADMIN'):
    import hashlib
    import hmac
    identity = wiki_workspace.WikiIdentity(user_id, login_id, role)
    ts = str(issued_at)
    return {
        'X-BuildIt-User-Id': user_id,
        'X-BuildIt-Login-Id': login_id,
        'X-BuildIt-Role': role,
        'X-BuildIt-Timestamp': ts,
        'X-BuildIt-Signature': hmac.new(secret.encode(), wiki_workspace.signature_payload(identity, ts), hashlib.sha256).hexdigest(),
        'X-BuildIt-Worker-Time': ts,
        'X-BuildIt-Worker-Signature': hmac.new(secret.encode(), f'mcp-worker\n{user_id}\n{ts}'.encode(), hashlib.sha256).hexdigest(),
    }


def test_given_f2r_verified_job_token_when_calling_wiki_mcp_then_owner_workspace_opens_without_api_key(monkeypatch, tmp_path):
    # given: F2R 프록시가 작업 열쇠를 확인하고 연결 주인(관리자) 신원 + 작업자 서명을 붙였다
    import time
    secret = 's' * 40
    monkeypatch.setenv('WIKI_IDENTITY_SECRET', secret)
    monkeypatch.setenv('BUILDIT_WIKI_WORKSPACE_CATALOG', str(tmp_path / 'catalog.db'))
    headers = _worker_headers(secret, issued_at=int(time.time()))

    # when
    response = _test_app(api_key='').post('/api/mcp', headers=headers)

    # then: API 키 설정 없이도 열리고, 관리자는 legacy 작업 공간
    assert response.status_code == 200
    assert response.json()['workspace_id'] == wiki_workspace.LEGACY_WORKSPACE_ID


def test_given_expired_worker_signature_when_calling_wiki_mcp_then_rejected(monkeypatch):
    # given: 5분이 지난 작업자 서명(만료된 작업 열쇠로 만든 요청과 같다)
    import time
    secret = 's' * 40
    monkeypatch.setenv('WIKI_IDENTITY_SECRET', secret)
    headers = _worker_headers(secret, issued_at=int(time.time()) - 600)

    # when
    response = _test_app().post('/api/mcp', headers=headers)

    # then
    assert response.status_code == 401


def test_given_identity_signature_without_worker_signature_when_calling_wiki_mcp_then_rejected(monkeypatch):
    # given: 일반 화면 신원 서명만 있고 작업자 서명은 없다
    import time
    secret = 's' * 40
    monkeypatch.setenv('WIKI_IDENTITY_SECRET', secret)
    headers = _worker_headers(secret, issued_at=int(time.time()))
    headers.pop('X-BuildIt-Worker-Signature')

    # when
    response = _test_app().post('/api/mcp', headers=headers)

    # then
    assert response.status_code == 401
