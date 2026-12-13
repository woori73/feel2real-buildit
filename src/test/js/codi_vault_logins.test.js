const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { used, removeRequest, rowHtml } = require('../../main/resources/static/js/codi_vault_logins.js');
const root = path.join(__dirname, '../../main/resources');

test('given a use time today when shown then it says 오늘 and the clock time', () => {
  // given
  const at = '2026-12-13T14:05:00';
  // when
  const text = used(at, '2026-12-13');
  // then
  assert.equal(text, '오늘 14:05');
});

test('given a use time on another day when shown then it is MM/DD, and nothing when never used', () => {
  // given / when / then
  assert.equal(used('2026-12-09T08:00:00', '2026-12-13'), '12/09');
  assert.equal(used(null, '2026-12-13'), '');
});

test('given each removal kind when building the request then it uses the existing delete or revoke endpoint', () => {
  // given
  const item = { remove: 'ITEM', removeId: 'a/b' };
  const session = { remove: 'SESSION', removeId: 'www.example.com' };
  const connection = { remove: 'CONNECTION', removeId: 'g1' };
  // when
  const [i, s, c] = [item, session, connection].map(removeRequest);
  // then
  assert.deepEqual([i.method, i.url, i.button], ['DELETE', '/api/codi/vault/items/a%2Fb', '지우기']);
  assert.deepEqual([s.method, s.url, s.button], ['DELETE', '/api/codi/vault/sessions?site=www.example.com', '지우기']);
  assert.deepEqual([c.method, c.url, c.button], ['POST', '/api/mcp/connections/g1/revoke', '끊기']);
  assert.equal(removeRequest({ remove: null, removeId: null }), null);
});

test('given a site row when rendered then it shows site, method, last use, approval and escapes text', () => {
  // given
  const row = {
    site: '홈택스<b>', approvedToday: true,
    ways: [
      { method: 'PC가 저장된 비밀번호로', lastUsedAt: '2026-12-13T09:30:00', note: null, remove: 'ITEM', removeId: 'x' },
      { method: '신청서 칸 채우기 3칸', lastUsedAt: null, note: null, remove: null, removeId: null },
    ],
  };
  // when
  const html = rowHtml(row, '2026-12-13');
  // then
  assert.match(html, /홈택스&lt;b&gt;/);
  assert.match(html, /오늘 승인함/);
  assert.match(html, /마지막 오늘 09:30/);
  assert.equal((html.match(/data-login-remove/g) || []).length, 1);
});

test('given the vault page when loaded then the one-screen list and fixed phone line sit on top', () => {
  // given
  const page = fs.readFileSync(path.join(root, 'templates/codi_settings.html'), 'utf8');
  // when
  const box = page.indexOf('id="loginBox"');
  // then
  assert.ok(box > page.indexOf('id="vaultSummary"') && box < page.indexOf('id="keysOnePlace"'));
  assert.match(page, /휴대폰 앱 로그인은 휴대폰의 자동 로그인\(구글·삼성 패스\)이 맡습니다\. 코디는 비밀번호를 보지 않습니다\./);
  assert.match(page, /codi_vault_logins\.js/);
});
