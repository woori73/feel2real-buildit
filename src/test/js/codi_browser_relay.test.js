const { test } = require('node:test');
const assert = require('node:assert/strict');
const relay = require('../../main/resources/static/js/codi_browser_relay.js');
const page = require('../../../mobile/codi/android/app/src/main/assets/codi-browser.js');

test('given 코디 앱 화면 주소 when 중계 주소를 만들면 then 같은 호스트의 wss /ws/codi-browser', () => {
  // given / when / then
  assert.equal(relay.socketUrl({ protocol: 'https:', host: 'app.example.com' }), 'wss://app.example.com/ws/codi-browser');
  assert.equal(relay.socketUrl({ protocol: 'http:', host: 'localhost:8080' }), 'ws://localhost:8080/ws/codi-browser');
});

test('given 서버 글 when 명령으로 읽으면 then 아는 동작만 받고 나머지는 버린다', () => {
  // given / when / then
  assert.deepEqual(relay.parseCommand('{"id":"a","method":"click","params":{"ref":"e1"}}'),
    { id: 'a', method: 'click', params: { ref: 'e1' } });
  assert.deepEqual(relay.parseCommand('{"id":"b","method":"read"}'), { id: 'b', method: 'read', params: {} });
  assert.equal(relay.parseCommand('{"id":"c","method":"eval","params":{}}'), null);
  assert.equal(relay.parseCommand('{"method":"read"}'), null);
  assert.equal(relay.parseCommand('not json'), null);
});

test('given 플러그인 결과·오류 when 답을 만들면 then PortalProtocol 답 모양', () => {
  // given / when
  const ok = JSON.parse(relay.success('a', { title: 't' }));
  const bad = JSON.parse(relay.failure('b', new Error('browser_closed')));
  // then
  assert.deepEqual(ok, { id: 'a', status: 'success', result: { title: 't' } });
  assert.deepEqual(bad, { id: 'b', status: 'error', error: 'browser_closed' });
});

test('given 끊긴 횟수 when 다시 붙을 때를 정하면 then 1초부터 두 배, 30초 상한', () => {
  // given / when / then
  assert.equal(relay.backoff(0), 1000);
  assert.equal(relay.backoff(3), 8000);
  assert.equal(relay.backoff(10), 30000);
});

test('given 페이지 요소 when 역할·type을 정하면 then 폼을 제출하는 단추만 submit', () => {
  // given / when / then
  assert.equal(page.roleOf('a', '', ''), 'link');
  assert.equal(page.roleOf('input', 'password', ''), 'textbox');
  assert.equal(page.roleOf('div', '', 'Button'), 'button');
  assert.equal(page.typeOf('button', 'submit', true), 'submit');
  assert.equal(page.typeOf('button', 'submit', false), 'button');
  assert.equal(page.typeOf('button', 'button', true), 'button');
  assert.equal(page.typeOf('input', 'password', true), 'password');
  assert.equal(page.typeOf('input', '', false), 'text');
});

test('given 긴 페이지 글 when 자르면 then 한 줄로 줄여 상한까지', () => {
  // given / when / then
  assert.equal(page.clip('  가 \n\n 나  ', 10), '가 나');
  assert.equal(page.clip('abcdef', 3), 'abc');
  assert.equal(page.clip(null, 3), '');
});

test('given 주민등록번호가 보이는 글 when 내보내면 then 뒷자리만 가리고 전화번호·날짜는 그대로', () => {
  // given / when / then
  assert.equal(page.mask('900101-1234567 확인'), '900101-******* 확인');
  assert.equal(page.mask('9001011234567'), '900101*******');
  assert.equal(page.mask('010-1234-5678 2026-12-25'), '010-1234-5678 2026-12-25');
});

test('given 웹 화면이 대화 위를 덮음 when 자리를 정하면 then 카드가 있으면 맨 아래, 없으면 답 첫머리가 웹 화면 바로 아래', () => {
  // given
  const log = { scrollTop: 300, scrollHeight: 2000, height: 1000 };
  // when / then
  assert.equal(relay.followTop({ ...log, card: true, answerTop: 100 }), 2000);
  assert.equal(relay.followTop({ ...log, card: false, answerTop: null }), 2000);
  assert.equal(relay.followTop({ ...log, card: false, answerTop: 700 }), 572);
  assert.equal(relay.followTop({ ...log, card: false, answerTop: 700, panel: 0.62 }), 372); // 0.4.79까지의 앱
  assert.equal(relay.followTop({ ...log, scrollTop: 0, card: false, answerTop: 100 }), 0);
});
