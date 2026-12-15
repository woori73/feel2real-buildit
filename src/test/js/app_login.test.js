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
