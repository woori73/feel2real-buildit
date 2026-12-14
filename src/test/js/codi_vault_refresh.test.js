// 「코디 금고」 한 화면: 어느 칸에서 지워도 맨 위 목록·요약·아래 칸이 새로고침 없이 바로 다시 읽힌다.
// 금고 화면의 네 스크립트를 가짜 문서·가짜 서버 위에서 그대로 돌린다. 값은 모두 가짜다.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const JS = path.join(__dirname, '../../main/resources/static/js');
const SCRIPTS = ['codi_vault_logins.js', 'codi_settings.js', 'codi_service_keys.js', 'codi_vault_memory.js'];

function emitter(extra = {}) {
  const handlers = {};
  return Object.assign({
    addEventListener(type, fn) { (handlers[type] ||= []).push(fn); },
    dispatchEvent(ev) { for (const fn of handlers[ev.type] || []) fn(ev); return true; },
    fire(type, ev) { return Promise.all((handlers[type] || []).map((fn) => fn({ type, ...ev }))); },
  }, extra);
}

function page() {
  const elements = {};
  const element = (key) => (elements[key] ||= emitter({
    innerHTML: '', textContent: '', hidden: false, disabled: false, dataset: {},
    querySelector: () => element(key + ' >'), reset() {}, elements: {},
  }));
  const document = emitter({
    querySelector: (s) => element(s),
    querySelectorAll: () => [],
    getElementById: (id) => element('#' + id),
  });
  const calls = [];
  const replies = {
    'GET /api/codi/vault': { ready: true, items: [], devices: [], alerts: [], switches: {}, savedCount: 1, usedToday: 0 },
    'GET /api/codi/vault/events': [],
    'GET /api/codi/vault/approvals': [],
    'GET /api/codi/vault/memory': { profile: [], sites: [] },
    'DELETE /api/codi/vault?confirm=ALL': { deleted: 3 },
    'GET /api/codi/vault/logins': [{ site: '가 사이트', approvedToday: null,
      ways: [{ method: '로그인 유지 12/20까지', lastUsedAt: null, note: null, remove: 'SESSION', removeId: 'www.example.com' }] }],
  };
  const fetch = async (url, options = {}) => {
    const method = options.method || 'GET';
    calls.push(method + ' ' + url);
    const body = replies[method + ' ' + url];
    return { ok: true, status: body === undefined ? 204 : 200, headers: { get: () => null },
      json: async () => body, text: async () => '' };
  };
  class CustomEvent { constructor(type) { this.type = type; } }
  const context = vm.createContext({ document, fetch, confirm: () => true, CustomEvent, Date, Number, String,
    encodeURIComponent, JSON, Object, Error, setTimeout, console });
  for (const file of SCRIPTS) vm.runInContext(fs.readFileSync(path.join(JS, file), 'utf8'), context, { filename: file });
  return { document, element, calls };
}

const settle = async () => { for (let i = 0; i < 20; i++) await new Promise((r) => setImmediate(r)); };
/** closest(selector)가 이 속성을 가진 버튼을 돌려주는 가짜 클릭 대상. */
const target = (attr, dataset, extra = {}) => ({ closest: (s) => (s === attr ? { dataset, disabled: false, ...extra } : null) });
const after = (calls, marker) => calls.slice(calls.indexOf(marker) + 1);

test('given the vault page when 로그인 유지 [지우기] below is pressed then the top list and summary reload without a page reload', async () => {
  // given
  const { document, calls } = page();
  await settle();
  // when
  await document.fire('click', { target: target('[data-forget]', { forget: 'www.example.com' }) });
  await settle();
  // then
  const later = after(calls, 'DELETE /api/codi/vault/sessions?site=www.example.com');
  assert.ok(later.includes('GET /api/codi/vault/logins'), later.join('\n'));
  assert.ok(later.includes('GET /api/codi/vault'));
  assert.ok(later.includes('GET /api/codi/vault/memory'));
});

test('given the vault page when a saved item, a shipping address or everything is deleted below then the top list reloads', async () => {
  for (const [attr, dataset, marker] of [
    ['[data-delete]', { delete: 'item-1' }, 'DELETE /api/codi/vault/items/item-1'],
    ['[data-remove]', { remove: 'item-2' }, 'DELETE /api/codi/vault/items/item-2'],
    ['[data-device]', { device: 'pc-1' }, 'DELETE /api/codi/vault/devices/pc-1'],
  ]) {
    // given
    const { document, calls } = page();
    await settle();
    // when
    await document.fire('click', { target: target(attr, dataset) });
    await settle();
    // then
    const later = after(calls, marker);
    assert.ok(calls.includes(marker), marker);
    assert.ok(later.includes('GET /api/codi/vault/logins'), marker + '\n' + later.join('\n'));
    assert.ok(later.includes('GET /api/codi/vault/memory'), marker);
  }
  // given
  const { element, calls } = page();
  await settle();
  // when
  await element('#deleteAll').fire('click', {});
  await settle();
  // then
  assert.ok(after(calls, 'DELETE /api/codi/vault?confirm=ALL').includes('GET /api/codi/vault/logins'));
});

test('given the top list when its own [지우기] is pressed then the lower 로그인 유지 section and the summary reload too', async () => {
  // given
  const { element, calls } = page();
  await settle();
  const button = { dataset: { loginRemove: '0' }, disabled: false, closest: () => ({ dataset: { row: '0' } }) };
  // when
  await element('#logins').fire('click', { target: { closest: (s) => (s === '[data-login-remove]' ? button : null) } });
  await settle();
  // then
  const later = after(calls, 'DELETE /api/codi/vault/sessions?site=www.example.com');
  assert.ok(later.includes('GET /api/codi/vault/memory'), later.join('\n'));
  assert.ok(later.includes('GET /api/codi/vault'));
  assert.ok(later.includes('GET /api/codi/vault/logins'));
});

test('given the vault page when scripts change then the changed scripts carry new cache versions', () => {
  // given
  const html = fs.readFileSync(path.join(__dirname, '../../main/resources/templates/codi_settings.html'), 'utf8');
  // when / then
  assert.match(html, /codi_settings\.js\?v=one-screen-2/);
  assert.match(html, /codi_vault_memory\.js\?v=one-screen-2/);
});
