const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const STATIC = path.resolve(__dirname, '../../main/resources/static');

test('manifest: 시작 화면은 관리자 바로가기(/easy/app), 아이콘 파일이 실제로 있다', () => {
  // given
  const m = JSON.parse(fs.readFileSync(path.join(STATIC, 'manifest.json'), 'utf8'));
  // when & then
  assert.equal(m.start_url, '/easy/app');
  assert.equal(m.display, 'standalone');
  assert.ok(m.icons.some(i => i.sizes === '512x512' && i.purpose === 'maskable'));
  for (const icon of m.icons) assert.ok(fs.existsSync(path.join(STATIC, icon.src)), icon.src);
});

test('service worker: 화면 이동(GET navigate)만 다루고 API·파일·POST는 건드리지 않는다(개인 자료 저장 안 함)', () => {
  // given
  global.self = { addEventListener() {}, skipWaiting() {}, clients: { claim() {} } };
  const sw = require(path.join(STATIC, 'sw.js'));
  // when & then
  assert.equal(sw.isNavigation({ mode: 'navigate', method: 'GET' }), true);
  assert.equal(sw.isNavigation({ mode: 'cors', method: 'GET' }), false);
  assert.equal(sw.isNavigation({ mode: 'navigate', method: 'POST' }), false);
  assert.equal(sw.OFFLINE_URL, '/offline.html');
  const src = fs.readFileSync(path.join(STATIC, 'sw.js'), 'utf8');
  assert.equal((src.match(/cache\.add\(/g) || []).length, 1, '미리 저장하는 것은 연결 끊김 안내 1개뿐');
  assert.ok(!/cache\.put\(/.test(src), '응답을 저장하지 않는다');
});

test('학원 관리의 내부 메뉴는 각 화면에서 시작 화면으로 돌아올 수 있다', () => {
  const template = name => fs.readFileSync(path.resolve(STATIC, '../templates', name + '.html'), 'utf8');
  const start = JSON.parse(fs.readFileSync(path.join(STATIC, 'manifest.json'), 'utf8')).start_url;
  const app = template('easy/app');
  const destinations = new Set([...app.matchAll(/class="tile" href="([^"#]+)/g)].map(match => match[1]));
  const views = {
    '/easy/records': 'easy/records', '/easy/attendance': 'easy/attendance',
    '/admin/coord/approvals': 'admin/coord_approvals', '/easy/payments': 'easy/payments',
    '/dashboard/parent-notices': 'dashboard_parent_notices', '/dashboard/exam-results': 'dashboard_exam_results',
    '/easy/student-app': 'easy/student_app', '/easy/exam-security/lens': 'easy/exam_security_lens'
  };
  const shared = template('fragments/_admin_topnav');
  for (const url of destinations) {
    const page = template(views[url]);
    const navigation = page.includes('fragments/_admin_topnav :: topnav(') ? shared : page;
    assert.ok(navigation.includes('href="' + start + '">‹ 학원 관리 홈</a>'), url);
  }
  assert.equal(destinations.size, Object.keys(views).length);
  assert.match(app, /href="https:\/\/claude\.ai\/new" target="_blank" rel="noopener"/);
});

test('given 학원 관리 홈 when 머리말과 첫 칸을 보면 then 말로 시키는 일은 코디로 안내하고 코디 대화로 가는 칸이 있다', () => {
  // given
  const app = fs.readFileSync(path.resolve(STATIC, '../templates/easy/app.html'), 'utf8');
  // when
  const header = app.match(/<header>[\s\S]*?<\/header>/)[0];
  // then
  assert.ok(!header.includes('Claude 앱에서'), '코디 앱 사용자에게 다른 앱으로 가라고 하지 않는다');
  assert.ok(header.includes('코디에게'));
  assert.match(app, /<a class="tile codi" href="\/codi">/);
});

test('given 배포 중 앞단이 502·504를 줄 때 when 화면을 이동하면 then 자동 다시 연결 안내를 보여 준다', async () => {
  // given
  global.self = { addEventListener() {}, skipWaiting() {}, clients: { claim() {} } };
  const sw = require(path.join(STATIC, 'sw.js'));
  const offline = { status: 200, offline: true };
  const net = status => ({ fetch: async () => ({ status }), caches: { match: async url => url === sw.OFFLINE_URL ? offline : undefined } });
  // when / then
  assert.equal(await sw.navigate({}, net(502)), offline);
  assert.equal(await sw.navigate({}, net(504)), offline);
  assert.deepEqual(await sw.navigate({}, net(200)), { status: 200 });
  assert.deepEqual(await sw.navigate({}, net(503)), { status: 503 }, '서버가 직접 준 안내는 그대로');
  assert.deepEqual(await sw.navigate({}, net(404)), { status: 404 });
});

test('given 인터넷이 끊겼을 때 when 화면을 이동하면 then 안내를 보여 주고, 안내가 아직 없으면 502를 그대로 둔다', async () => {
  // given
  const sw = require(path.join(STATIC, 'sw.js'));
  const offline = { status: 200 };
  const down = { fetch: async () => { throw new TypeError('offline'); }, caches: { match: async () => offline } };
  const empty = { fetch: async () => ({ status: 502 }), caches: { match: async () => undefined } };
  // when / then
  assert.equal(await sw.navigate({}, down), offline);
  assert.deepEqual(await sw.navigate({}, empty), { status: 502 });
});

test('given 연결 안내 화면 when 열리면 then 몇 초 뒤 같은 주소를 스스로 다시 연다', () => {
  // given
  const html = fs.readFileSync(path.join(STATIC, 'offline.html'), 'utf8');
  // when / then
  assert.match(html, /location\.reload\(\)/);
  assert.match(html, /setInterval\(/);
  assert.match(html, /addEventListener\('online'/);
  assert.match(html, /새 버전으로 바뀌는 중/);
});

test('given 숙제 알림 신호 when 내용을 가져오면 then 서버 글을 쓰고 로그인이 풀렸으면 앱을 열라고만 한다', async () => {
  // given
  const sw = require(path.join(STATIC, 'sw.js'));
  const registration = { pushManager: { getSubscription: async () => ({ endpoint: 'https://x' }) } };
  const ok = { registration, fetch: async () => ({ ok: true, json: async () => ({ title: 't', body: '숙제: 40쪽' }) }) };
  const out = { registration, fetch: async () => ({ ok: false }) };
  // when & then
  assert.equal((await sw.pushMessage(ok)).body, '숙제: 40쪽');
  assert.match((await sw.pushMessage(out)).body, /앱을 열어/);
});

test('given 선생님 휴대폰 when 신호가 오면 then 학생 쪽이 거절해도 선생님 로그인으로 글을 가져와 원장용 앱을 연다', async () => {
  // given
  const sw = require('../../main/resources/static/sw.js');
  const net = { registration: { pushManager: { getSubscription: async () => ({ endpoint: 'x' }) } },
    fetch: async url => url.includes('/teacher-app/') ? { ok: true, json: async () => ({ title: '하늘', body: '네' }) } : { ok: false } };
  // when
  const shown = await sw.pushMessage(net);
  // then
  assert.deepEqual(shown, { title: '하늘', body: '네', url: '/teacher?app=1' });
});
