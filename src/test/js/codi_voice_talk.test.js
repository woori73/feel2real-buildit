const { test } = require('node:test');
const assert = require('node:assert/strict');
const { speakableText, callCardLines, createTalkLoop } = require('../../main/resources/static/js/codi_voice_talk.js');

const tick = () => new Promise(resolve => setImmediate(resolve));

test('given 굵게 표시·여러 공백 when 읽을 글 정리 then 기호 없이 한 줄', () => {
  // given
  const text = '**민수**   3시에\n왔어요';
  // when
  const result = speakableText(text);
  // then
  assert.equal(result, '민수 3시에 왔어요');
});

test('given 값 빠진 통화 카드 when 표시 문구 then 확인 필요로 채움', () => {
  // given
  const card = { callerName: null, purpose: '겨울 특강 문의', callbackTime: null, callerLast4: '1234' };
  // when
  const lines = callCardLines(card);
  // then
  assert.equal(lines.title, '이름 미확인 (뒷자리 1234)');
  assert.equal(lines.purpose, '용건: 겨울 특강 문의');
  assert.equal(lines.callback, '회신 희망: 확인 필요');
});

test('given 음성 대화 시작 when 듣기→보내기→답 then 답을 소리로 읽고 다시 듣는다', async () => {
  // given
  const heard = ['민수 3시에 왔어', ''], sent = [], spoken = [], states = [], messages = [];
  const loop = createTalkLoop({
    listen: async () => heard.shift() ?? '',
    send: async text => { sent.push(text); return '민수 학생 15:00 등원 초안입니다.'; },
    speak: async text => { spoken.push(text); },
    state: s => states.push(s), message: m => messages.push(m), maxMisses: 1
  });
  // when
  loop.start();
  for (let i = 0; i < 10; i++) await tick();
  // then
  assert.deepEqual(sent, ['민수 3시에 왔어']);
  assert.deepEqual(spoken, ['민수 학생 15:00 등원 초안입니다.']);
  assert.deepEqual(states.slice(0, 4), ['listening', 'thinking', 'speaking', 'listening']);
  assert.equal(states.at(-1), 'idle');
  assert.equal(loop.isRunning(), false);
  assert.match(messages[0], /듣지 못해/);
});

test('given 듣는 중 when 멈춤 then 보내지 않고 idle', async () => {
  // given
  let release;
  const sent = [], states = [];
  const loop = createTalkLoop({
    listen: () => new Promise(resolve => { release = resolve; }),
    send: async text => { sent.push(text); return '답'; }, speak: async () => {},
    state: s => states.push(s), message: () => {}
  });
  loop.start(); await tick();
  // when
  loop.stop(); release('늦게 들린 말'); await tick();
  // then
  assert.deepEqual(sent, []);
  assert.equal(states.at(-1), 'idle');
});

test('given 답이 비어 옴 when 음성 대화 then 멈추고 안내', async () => {
  // given
  const messages = [];
  const loop = createTalkLoop({
    listen: async () => '오늘 수업 확인해줘', send: async () => '', speak: async () => {},
    state: () => {}, message: m => messages.push(m)
  });
  // when
  loop.start(); for (let i = 0; i < 5; i++) await tick();
  // then
  assert.equal(loop.isRunning(), false);
  assert.match(messages[0], /답을 받지 못해/);
});

test('given 전화 대화 when 한두 어절만 확정되면 then 글은 직접 확인하고 자동 전송하지 않는다',async()=>{
  for(const fragment of ['오늘','오늘 수업']){
    let sends=0;const messages=[];
    const loop=createTalkLoop({listen:async()=>fragment,send:async()=>{sends++;},speak:async()=>{},state:()=>{},message:s=>messages.push(s)});
    loop.start();await tick();
    assert.equal(sends,0);assert.equal(loop.isRunning(),false);assert.match(messages[0],/입력 내용/);
  }
});

test('given 짧은 대답 when 끝 문장부호가 있어도 then 들은 말을 메시지로 전송', async () => {
  for (const reply of ['네', '응!', '예.', '맞아?', '맞아요…', '그래', '아니', '아니요', '아니오', '아냐', '취소。']) {
    const sent = [];
    const loop = createTalkLoop({
      listen: async () => reply, send: async text => { sent.push(text); return ''; },
      speak: async () => {}, state() {}, message() {}
    });
    loop.start(); await tick();
    assert.deepEqual(sent, [reply]);
  }
});

test('given 승인 카드나 직전 질문 when 그거 해 then 짧은 답을 메시지로 한 번 전송', async () => {
  const sent = [];
  const loop = createTalkLoop({
    expectsReply: () => true, listen: async () => '그거 해',
    send: async text => { sent.push(text); return ''; }, speak: async () => {}, state() {}, message() {}
  });
  loop.start(); await tick();
  assert.deepEqual(sent, ['그거 해']);
});
