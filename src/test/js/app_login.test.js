const assert = require('node:assert/strict');
const test = require('node:test');
const AppLogin = require('../../main/resources/static/js/app_login.js');

function doc(nodes) {
  return { querySelector: (sel) => nodes[sel] || null };
}

test('given 시작 화면(구글) when 열림 then 구글 로그인 양식을 바로 보낸다', () => {
  // given
  let sent = false;
  const form = { tagName: 'FORM', submit: () => { sent = 'plain'; },
    querySelector: () => ({ click: () => { sent = true; } }) };
  const d = doc({ '[data-app-login-start]': { getAttribute: () => 'google' }, 'form[action="/auth/google/quick"]': form });
  // when
  const r = AppLogin.run(d, { location: { assign() {} } });
  // then
  assert.equal(r, 'start');
  assert.equal(sent, true);
});

test('given 시작 화면(네이버) when 열림 then 네이버 시작 주소로 간다', () => {
  // given
  let went = null;
  const link = { tagName: 'A', getAttribute: () => '/auth/naver/start' };
  const d = doc({ '[data-app-login-start]': { getAttribute: () => 'naver' }, '[data-app-login-naver]': link });
  // when
  AppLogin.run(d, { location: { assign: (u) => { went = u; } } });
  // then
  assert.equal(went, '/auth/naver/start');
});

test('given 끝 화면 when 열림 then 코디 앱 intent 주소를 바로 연다', () => {
  // given
  let went = null;
  const d = doc({ '[data-app-login-finish]': { getAttribute: () => 'intent://login?code=x#Intent;scheme=codi;end' } });
  // when
  const r = AppLogin.run(d, { location: { assign: (u) => { went = u; } } });
  // then
  assert.equal(r, 'finish');
  assert.match(went, /^intent:\/\/login/);
});

function appWin(opened) {
  return {
    location: { origin: 'https://x.test', assign: (u) => opened.push('assign:' + u) },
    Capacitor: { isNativePlatform: () => true, Plugins: { AppLauncher: { openUrl: ({ url }) => { opened.push(url); return Promise.resolve(); } } } },
  };
}

function eventDoc() {
  const handlers = {};
  return {
    handlers,
    querySelector: () => null,
    addEventListener: (type, fn) => { handlers[type] = fn; },
  };
}

function ev(target) {
  const e = { target, prevented: false };
  e.preventDefault = () => { e.prevented = true; };
  e.stopPropagation = () => {};
  return e;
}

test('given 코디 앱 안 when 구글 간편 로그인 양식을 보냄 then 막고 크롬에서 앱 간편 로그인을 연다', () => {
  // given
  const opened = [];
  const d = eventDoc();
  AppLogin.run(d, appWin(opened));
  const e = ev({ getAttribute: (k) => (k === 'action' ? '/auth/google/quick' : null) });
  // when
  d.handlers.submit(e);
  // then
  assert.equal(e.prevented, true);
  assert.deepEqual(opened, ['https://x.test/auth/app-login/start?via=google']);
});

test('given 코디 앱 안 when 네이버 단추를 누름 then 크롬에서 네이버 앱 간편 로그인을 연다', () => {
  // given
  const opened = [];
  const d = eventDoc();
  AppLogin.run(d, appWin(opened));
  const link = { hasAttribute: (k) => k === 'data-naver-login', getAttribute: () => '/auth/naver/start' };
  const e = ev({ closest: () => link });
  // when
  d.handlers.click(e);
  // then
  assert.equal(e.prevented, true);
  assert.deepEqual(opened, ['https://x.test/auth/app-login/start?via=naver']);
});

test('given 일반 웹 브라우저 when 페이지 열림 then 단추를 가로채지 않는다', () => {
  // given
  const d = eventDoc();
  // when
  const r = AppLogin.run(d, { location: { assign() {} } });
  // then
  assert.equal(r, null);
  assert.equal(d.handlers.submit, undefined);
});

test('given 코디 앱 안에서 시작 화면이 열림 when 실행 then 크롬에서 다시 연다', () => {
  // given
  const opened = [];
  const d = doc({ '[data-app-login-start]': { getAttribute: () => 'kakao' } });
  // when
  const r = AppLogin.run(d, appWin(opened));
  // then
  assert.equal(r, 'outside');
  assert.deepEqual(opened, ['https://x.test/auth/app-login/start?via=kakao']);
});

test('given 다른 링크 when linkVia then 간편 로그인이 아니다', () => {
  // given
  const link = { hasAttribute: () => false, getAttribute: () => '/codi' };
  // when / then
  assert.equal(AppLogin.linkVia(link), null);
});

test('given 단추 없는 양식 when submitQuick then 양식을 그대로 보낸다', () => {
  // given
  let sent = false;
  const form = { querySelector: () => null, submit: () => { sent = true; } };
  // when
  AppLogin.submitQuick(form);
  // then
  assert.equal(sent, true);
});

function nativeWin(opts) {
  const log = [];
  const win = {
    log,
    location: { origin: 'https://x.test', assign: (u) => log.push('go:' + u) },
    alert: (t) => log.push('alert:' + t),
    fetch: async (url, init) => {
      log.push('fetch:' + url + (init && init.body ? ' ' + init.body : ''));
      if (url === '/auth/app-login/native/config') return { json: async () => opts.config };
      return { ok: opts.serverOk, json: async () => opts.serverBody };
    },
    Capacitor: { isNativePlatform: () => true, Plugins: {
      CodiLogin: { google: opts.google, kakao: opts.kakao },
      AppLauncher: { openUrl: async ({ url }) => log.push('chrome:' + url) } } },
  };
  return win;
}

test('given 새 앱 when 구글 기본 로그인 성공 then 같은 화면에서 서버로 보내고 코디로 간다', async () => {
  // given
  const win = nativeWin({ config: { google: 'web-client' }, google: async ({ clientId }) => ({ token: 'id-' + clientId }),
    serverOk: true, serverBody: { next: '/codi' } });
  // when
  const r = await AppLogin.nativeLogin(win, 'google');
  // then
  assert.equal(r, 'in');
  assert.ok(win.log.includes('fetch:/auth/app-login/native {"provider":"google","token":"id-web-client"}'));
  assert.equal(win.log.at(-1), 'go:/codi');
});

test('given 카카오 앱 키가 아직 없음 when 카카오 로그인 then 예전 크롬 왕복으로', async () => {
  // given
  const win = nativeWin({ config: { google: 'g', kakao: '' } });
  // when
  const r = await AppLogin.nativeLogin(win, 'kakao');
  // then
  assert.equal(r, 'outside');
  assert.equal(win.log.at(-1), 'chrome:https://x.test/auth/app-login/start?via=kakao');
});

test('given 사용자가 계정 고르기를 닫음 when 구글 then 아무 데도 가지 않는다', async () => {
  // given
  const win = nativeWin({ config: { google: 'g' }, google: async () => { throw { code: 'cancelled' }; } });
  // when
  const r = await AppLogin.nativeLogin(win, 'google');
  // then
  assert.equal(r, 'cancelled');
  assert.ok(!win.log.some((l) => l.startsWith('chrome:') || l.startsWith('go:')));
});

test('given 서버가 거절(같은 이메일 계정) when 구글 then 안내만 보인다', async () => {
  // given
  const win = nativeWin({ config: { google: 'g' }, google: async () => ({ token: 't' }),
    serverOk: false, serverBody: { message: '이미 가입한 계정' } });
  // when
  const r = await AppLogin.nativeLogin(win, 'google');
  // then
  assert.equal(r, 'refused');
  assert.equal(win.log.at(-1), 'alert:이미 가입한 계정');
});

test('given 새 앱 when 카카오 간편 로그인 then 앱 화면 안에서 동의값과 함께 카카오 로그인을 보낸다', () => {
  // given
  const made = [];
  const doc = {
    body: { appendChild: (el) => made.push(el) },
    createElement: (tag) => ({ tag, children: [], appendChild(c) { this.children.push(c); }, submit() { this.sent = true; } }),
  };
  // when
  const form = AppLogin.kakaoHere(doc);
  // then
  assert.equal(form.method, 'post');
  assert.equal(form.action, '/auth/kakao/quick');
  assert.deepEqual(form.children.map((c) => [c.name, c.value]), [['confirm14', 'true']]);
  assert.equal(made[0], form);
  assert.equal(form.sent, true);
});
