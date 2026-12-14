const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { inCodiApp, mount, CODI } = require('../../main/resources/static/js/codi_way_back.js');

const TEMPLATES = path.resolve(__dirname, '../../main/resources/templates');

function fakeDocument() {
  const nodes = {};
  const body = { children: [], prepend(node) { this.children.unshift(node); nodes[node.id] = node; } };
  return {
    body,
    getElementById: id => nodes[id] || null,
    createElement: tag => ({ tagName: tag, style: {} })
  };
}
const app = (pathname, platform = 'android') => ({ Capacitor: { getPlatform: () => platform }, location: { pathname } });

test('given 코디 앱 안 when 플랫폼을 보면 then 안드로이드·아이폰만 코디 앱이다', () => {
  // given / when / then
  assert.equal(inCodiApp(app('/easy/app')), true);
  assert.equal(inCodiApp(app('/easy/app', 'ios')), true);
  assert.equal(inCodiApp(app('/easy/app', 'web')), false);
  assert.equal(inCodiApp({ location: { pathname: '/easy/app' } }), false);
  assert.equal(inCodiApp(null), false);
});

test('given 코디 앱에서 학원 관리 홈을 열었을 때 when 화면이 뜨면 then 맨 위에 코디로 돌아가는 줄이 한 번만 붙는다', () => {
  // given
  const doc = fakeDocument();
  // when
  const first = mount(app('/easy/app'), doc);
  const second = mount(app('/easy/app'), doc);
  // then
  assert.equal(first, second);
  assert.equal(doc.body.children.length, 1);
  assert.equal(first.href, CODI);
  assert.equal(first.textContent, '‹ 코디로 돌아가기');
  assert.ok(!/Claude/.test(first.textContent));
});

test('given 브라우저·홈 화면 웹앱 when F2R 화면을 열면 then 아무것도 붙이지 않는다', () => {
  // given
  const doc = fakeDocument();
  // when
  const link = mount({ location: { pathname: '/easy/app' } }, doc);
  // then
  assert.equal(link, null);
  assert.equal(doc.body.children.length, 0);
});

test('given 코디 대화 화면 자체 when 열면 then 돌아가기 줄을 붙이지 않는다', () => {
  // given
  const doc = fakeDocument();
  // when / then
  assert.equal(mount(app('/codi'), doc), null);
  assert.equal(doc.body.children.length, 0);
});

test('given 코디 카드·학원 관리 홈에서 가는 F2R 화면들 when 템플릿을 보면 then 모두 돌아가기 스크립트를 싣는다', () => {
  // given
  const read = name => fs.readFileSync(path.join(TEMPLATES, name + '.html'), 'utf8');
  const tag = /<script defer src="\/js\/codi_way_back\.js\?v=[^"]+"><\/script>/;
  const shared = { '_pwa :: head': read('fragments/_pwa'), '_admin_topnav :: head': read('fragments/_admin_topnav') };
  const pages = ['easy/app', 'admin/coord_approvals', 'easy/records', 'easy/attendance', 'easy/payments',
    'dashboard_parent_notices', 'dashboard_exam_results', 'easy/student_app', 'easy/exam_security_lens'];
  // when / then
  for (const name of pages) {
    const page = read(name);
    const loaded = tag.test(page) || Object.entries(shared).some(([key, html]) => page.includes(key) && tag.test(html));
    assert.ok(loaded, name);
  }
});
