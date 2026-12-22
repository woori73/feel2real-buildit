const { test } = require('node:test');
const assert = require('node:assert/strict');
const { handsMode, handState, nowView, startersView, cardsLabel, STARTERS, SAY } = require('../../main/resources/static/js/codi_hands_home.js');

test('given 코디 앱·웹·대화창 선택 when 첫 화면 판단 then 앱에서만 손 화면, 대화창을 고르면 대화창', () => {
  // given
  const app = 'Mozilla/5.0 (Linux; Android 14) Chrome/130 Mobile CodiApp/login1';
  const web = 'Mozilla/5.0 (Linux; Android 14) Chrome/130 Mobile';
  // when / then
  assert.equal(handsMode(app, null), true);
  assert.equal(handsMode(app, 'chat'), false);
  assert.equal(handsMode(web, null), false);
  assert.equal(handsMode(undefined, null), false);
  assert.equal(handsMode(app, null, true), false);
});

test('given 손 연결 상태들 when 한 줄로 then 준비·잠깐 문제·아직 안 됨을 구분', () => {
  // given
  const ready = { available: true, connected: true, enabled: true, online: true, accessibility: 'on' };
  // when / then
  assert.deepEqual(handState(ready), { tone: 'on', text: '코디 손 준비됨' });
  assert.equal(handState(null).tone, 'off');
  assert.equal(handState({ ...ready, available: false }).tone, 'off');
  assert.equal(handState({ ...ready, connected: false }).text, '코디 손이 아직 연결되지 않았어요.');
  assert.equal(handState({ ...ready, enabled: false }).tone, 'off');
  assert.equal(handState({ ...ready, online: false, reconnecting: true }).text, '휴대폰과 다시 연결하는 중이에요.');
  assert.equal(handState({ ...ready, accessibility: 'off' }).tone, 'warn');
  assert.equal(handState({ ...ready, accessibility: 'unknown' }).tone, 'on');
});

test('given 하는 중·예/아니요·답 쓰기 when 지금 일 카드 then 알맞은 모양과 멈추기', () => {
  // given
  const running = { running: true, goal: '블로그 읽기', line: '코디가 하는 중: 「더보기」 누름' };
  // when / then
  assert.deepEqual(nowView(running), { mode: 'run', goal: '블로그 읽기', line: '코디가 하는 중: 「더보기」 누름', canStop: true });
  assert.equal(nowView({ ...running, ask: '「보내기」 누를까요?', askFree: false }).mode, 'ask');
  assert.equal(nowView({ ...running, ask: '어느 방에 보낼까요?', askFree: true }).mode, 'reply');
  assert.equal(nowView({ ...running, ask: '어느 방에 보낼까요?', askFree: true }).line, '어느 방에 보낼까요?');
});

test('given 끝난 일·아무 일 없음 when 지금 일 카드 then 마지막 결과 또는 Claude 앱 안내, 멈추기 없음', () => {
  // given / when
  const done = nowView({ running: false, result: '글 3개를 읽었어요.' });
  const idle = nowView({ running: false });
  // then
  assert.deepEqual(done, { mode: 'done', goal: '', line: SAY.lastPrefix + '글 3개를 읽었어요.', canStop: false });
  assert.equal(idle.mode, 'idle');
  assert.equal(idle.line, SAY.idle);
  assert.equal(nowView(null).canStop, false);
});

test('given 손 준비·안 됨과 지금 일 when 처음 해 볼 일 카드 then 쉬는 중에만 보이고 준비됐을 때만 누를 수 있다', () => {
  // given / when / then
  assert.deepEqual(startersView('on', 'idle'), { show: true, enabled: true, needSetup: false });
  assert.deepEqual(startersView('on', 'done'), { show: true, enabled: true, needSetup: false });
  assert.deepEqual(startersView('off', 'idle'), { show: true, enabled: false, needSetup: true });
  assert.deepEqual(startersView('on', 'run'), { show: false, enabled: false, needSetup: false });
  assert.equal(startersView('warn', 'ask').show, false);
});

test('given 처음 해 볼 일 3장 when 목표 확인 then 지우기·보내기·결제를 하지 말라는 말이 들어 있다', () => {
  // given / when
  const goals = STARTERS.map((card) => card.goal);
  // then
  assert.equal(STARTERS.length, 3);
  assert.deepEqual(STARTERS.map((card) => card.id), ['home', 'brief', 'tidy']);
  goals.forEach((goal) => assert.match(goal, /(지우|보내|바꾸|누르지)[^.]*마/));
});

test('given 승인 카드 수 응답 when 버튼 글을 만들면 then 1건 이상만 「승인 기다리는 카드 N건 보기」, 없거나 잘못되면 숨김', () => {
  // given / when / then
  assert.equal(cardsLabel({ count: 2 }), '승인 기다리는 카드 2건 보기');
  assert.equal(cardsLabel({ count: 0 }), null);
  assert.equal(cardsLabel(null), null);
  assert.equal(cardsLabel({ count: 'x' }), null);
});
