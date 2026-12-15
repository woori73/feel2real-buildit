const assert = require('node:assert/strict');
const test = require('node:test');
const AppLogin = require('../../main/resources/static/js/app_login.js');

function doc(nodes) {
  return { querySelector: (sel) => nodes[sel] || null };
}

test('given 시작 화면(구글) when 열림 then 구글 로그인 양식을 바로 보낸다', () => {
  // given
  let sent = false;
  const form = { tagName: 'FORM', submit: () => { sent = true; } };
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
