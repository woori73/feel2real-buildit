const test = require('node:test');
const assert = require('node:assert/strict');
const { wire } = require('../../main/resources/static/js/teacher_tidy.js');
const hands = require('../../main/resources/static/js/codi_hands_home.js');
const ON = { connected: true, enabled: true, online: true };

function screen(replies) {
  const asked = [], waiting = [], sent = [];
  const button = { hidden: true, disabled: false, addEventListener: (type, run) => { button.press = run; } };
  const line = { textContent: '' };
  const doc = { getElementById: (id) => (id === 'taTidy' ? button : line) };
  const http = async (url, options) => { asked.push(url); if (options) sent.push(options.body.get('text')); const key = url.split('?')[0]; const next = replies[key]; return Array.isArray(next) ? next.shift() : next; };
  return { button, line, asked, sent, waiting, ready: wire(doc, hands, http, (run) => waiting.push(run)) };
}

test('given 코디 손이 없는 원장 when 앱을 열면 then 정리 단추가 보이지 않는다', async () => {
  // given
  const s = screen({ '/api/codi/phone': { connected: false } });
  // when
  await s.ready;
  // then
  assert.equal(s.button.hidden, true);
});

test('given 코디 손이 있는 원장 when 한 번 누르면 then 코디 앱과 같은 일을 시키고 결과를 보인다', async () => {
  // given
  const s = screen({ '/api/codi/phone': ON, '/api/codi/phone/now/start': { started: true },
    '/api/codi/phone/now': [{ running: true, line: '하는 중' }, { running: true, ask: '「비우기」 누를까요?' }, { running: false, result: '완료: 비우기' }] });
  await s.ready;
  assert.equal(s.button.hidden, false);
  // when
  await s.button.press();
  // then
  assert.equal(s.sent[0], hands.STARTERS.find((c) => c.id === 'tidy').goal);
  assert.equal(s.line.textContent, '정리하고 있어요.');
  assert.equal(s.button.disabled, true);
  await s.waiting.shift()();
  assert.match(s.line.textContent, /비우기/);
  await s.waiting.shift()();
  assert.equal(s.line.textContent, '완료: 비우기');
  assert.equal(s.button.disabled, false);
  assert.equal(s.waiting.length, 0);
});

test('given 휴대폰이 꺼져 있음 when 누르면 then 이유를 보이고 다시 누를 수 있다', async () => {
  // given
  const s = screen({ '/api/codi/phone': ON, '/api/codi/phone/now/start': { started: false, line: '휴대폰과 연결이 끊겼어요.' } });
  await s.ready;
  // when
  await s.button.press();
  // then
  assert.equal(s.line.textContent, '휴대폰과 연결이 끊겼어요.');
  assert.equal(s.button.disabled, false);
});

test('given 정리 일 when 목표를 보면 then 휴지통만 비우고 다른 파일과 우리 앱은 지우지 않게 한다', () => {
  // given / when
  const goal = hands.STARTERS.find((c) => c.id === 'tidy').goal;
  // then
  assert.match(goal, /휴지통만 비워 줘/);
  assert.match(goal, /다른 파일·사진·앱은 지우지 마/);
  assert.match(goal, /F2R 앱은 휴대폰이 삭제하라고 해도 절대 누르지 마/);
});
