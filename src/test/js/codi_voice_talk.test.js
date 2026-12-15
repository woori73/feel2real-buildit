const { test } = require('node:test');
const assert = require('node:assert/strict');
const { speakableText, callCardLines, createTalkLoop, createAudioGate, talkBlockedReason } = require('../../main/resources/static/js/codi_voice_talk.js');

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

test('given 코디가 질문한 뒤 when 「관악캠퍼스가 맞다」 두 어절 대답 then 멈추지 않고 그대로 보낸다', async () => {
  // given: 「서울대학교 관악캠퍼스로 가시는 게 맞나요?」에 대한 대답
  const sent = [], messages = [];
  const loop = createTalkLoop({
    listen: async () => '관악캠퍼스가 맞다', send: async text => { sent.push(text); return ''; },
    speak: async () => {}, state() {}, message: m => messages.push(m)
  });
  // when
  loop.start(); for (let i = 0; i < 5; i++) await tick();
  // then: 짧다고 멈추지 않고 메시지로 보낸다(답이 비어 멈춘 안내만 남는다).
  assert.deepEqual(sent, ['관악캠퍼스가 맞다']);
  assert.ok(!messages.some(m => /짧게 들렸어요/.test(m)));
});

test('given 한 어절 대답·일반 짧은 말 when 전화 대화 then 그대로 보낸다', async () => {
  for (const spoken of ['응', '오늘', '오늘 수업', '취소해']) {
    // given
    const sent = [];
    const loop = createTalkLoop({
      listen: async () => spoken, send: async text => { sent.push(text); return ''; },
      speak: async () => {}, state() {}, message() {}
    });
    // when
    loop.start(); await tick();
    // then
    assert.deepEqual(sent, [spoken]);
  }
});

test('given 빈 결과·문장부호만 두 번 when 전화 대화 then 보내지 않고 기존 안내로 멈춘다', async () => {
  // given
  const heard = ['', '…'], sent = [], messages = [];
  const loop = createTalkLoop({
    listen: async () => heard.shift() ?? '', send: async text => { sent.push(text); return '답'; },
    speak: async () => {}, state() {}, message: m => messages.push(m)
  });
  // when
  loop.start(); for (let i = 0; i < 5; i++) await tick();
  // then
  assert.deepEqual(sent, []);
  assert.equal(loop.isRunning(), false);
  assert.deepEqual(messages, ['말소리를 두 번 듣지 못해 음성 대화를 멈췄습니다.']);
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
    listen: async () => '그거 해',
    send: async text => { sent.push(text); return ''; }, speak: async () => {}, state() {}, message() {}
  });
  loop.start(); await tick();
  assert.deepEqual(sent, ['그거 해']);
});

test('given 답 읽기 재생 중 when 전화 버튼 then 소리를 먼저 멈추고 기다린 뒤 듣기 시작', async () => {
  // given: 재생 중인 소리
  const order = [];
  let playing = true;
  const gate = createAudioGate({
    stopPlayback: () => { order.push('stop'); const was = playing; playing = false; return was; },
    settle: async ms => { order.push('settle ' + ms); }
  });
  const loop = createTalkLoop({
    prepare: () => gate.beginCall(),
    listen: async () => { order.push('listen'); return ''; },
    send: async () => '', speak: async () => {}, state: () => {}, message: () => {}, maxMisses: 1
  });
  // when
  loop.start(); for (let i = 0; i < 5; i++) await tick();
  // then: 멈춤 → 포커스가 풀릴 틈 → 듣기 순서, 재생은 꺼져 있다.
  assert.deepEqual(order.slice(0, 3), ['stop', 'settle 400', 'listen']);
  assert.equal(playing, false);
});

test('given 재생 중인 소리 없음 when 전화 버튼 then 기다리지 않고 바로 듣는다', async () => {
  const order = [];
  const gate = createAudioGate({ stopPlayback: () => false, settle: async () => { order.push('settle'); } });
  const loop = createTalkLoop({
    prepare: () => gate.beginCall(), listen: async () => { order.push('listen'); return ''; },
    send: async () => '', speak: async () => {}, state: () => {}, message: () => {}, maxMisses: 1
  });
  loop.start(); for (let i = 0; i < 5; i++) await tick();
  assert.deepEqual(order[0], 'listen');
});

test('given 전화 중 when 답 읽기 then 잠겨 있고, 전화가 끝나면 다시 읽을 수 있다', async () => {
  // given
  const gate = createAudioGate({ stopPlayback: () => false });
  assert.equal(gate.canListenAloud(), true);
  // when: 전화 시작
  await gate.beginCall();
  // then
  assert.equal(gate.canListenAloud(), false);
  // when: 전화 끝
  gate.endCall();
  // then
  assert.equal(gate.canListenAloud(), true);
});

test('given 전화 시작 전 멈춤 when 소리 정리 중 then 듣기를 시작하지 않는다', async () => {
  let release, listened = 0;
  const loop = createTalkLoop({
    prepare: () => new Promise(resolve => { release = resolve; }),
    listen: async () => { listened++; return ''; },
    send: async () => '', speak: async () => {}, state: () => {}, message: () => {}
  });
  loop.start(); await tick();
  loop.stop(); release(); await tick();
  assert.equal(listened, 0);
});

test('given 전화를 시작할 수 없는 상태 when 전화 버튼 then 조용히 무시하지 않고 이유를 알려 준다', () => {
  assert.match(talkBlockedReason({ signedIn: false, dictating: false, draft: '' }), /로그인/);
  assert.match(talkBlockedReason({ signedIn: true, dictating: true, draft: '' }), /받아쓰기/);
  assert.match(talkBlockedReason({ signedIn: true, dictating: false, draft: '초안 남음' }), /입력창/);
  assert.equal(talkBlockedReason({ signedIn: true, dictating: false, draft: '  ' }), '');
});

test('given 원장의 말 when 답 읽기 방식을 선택하면 then 이번 답·계속·끄기를 구분한다', () => {
  const { readCommand } = require('../../main/resources/static/js/codi_voice_talk.js');
  for (const text of ['대답을 소리로 하세요.', '내일 일정은 소리로 답해', '읽어 줘', '말로 해 줘']) {
    assert.equal(readCommand(text), 'once', text);
  }
  for (const text of ['계속 소리로', '앞으로 읽어 주세요']) assert.equal(readCommand(text), 'always', text);
  for (const text of ['소리 꺼 줘', '글로만 답해 주세요', '그만 읽어 줘' , '이제 읽지 마']) assert.equal(readCommand(text), 'off', text);
  for (const text of ['“읽어 줘”를 영어로 번역해', '정말로 해 줘', '오늘 수업 알려 줘']) assert.equal(readCommand(text), null, text);
});

// ---------- 코디 통화를 다른 앱에서도 이어 가기 ----------
const { endsWhenHidden, screenFile, createCallBridge, overlayQuestion } = require('../../main/resources/static/js/codi_voice_talk.js');

function fakeCallPlugin({ overlay = false } = {}) {
  const listeners = {}, calls = [];
  return {
    calls, listeners,
    addListener: async (name, callback) => { listeners[name] = callback; return { remove() {} }; },
    start: async () => { calls.push('start'); return { overlay, active: true }; },
    stop: async () => { calls.push('stop'); },
    overlayStatus: async () => { calls.push('overlayStatus'); return { overlay }; },
    openOverlaySettings: async () => { calls.push('openOverlaySettings'); return { overlay }; }
  };
}

test('given 앱 통화 알림이 켜진 통화 when 다른 앱으로 가 화면이 숨겨짐 then 통화를 끝내지 않는다', () => {
  // given
  const state = { calling: true, background: true };
  // when
  const ends = endsWhenHidden(state);
  // then
  assert.equal(ends, false);
});

test('given 통화 알림 장치가 없는 브라우저 통화 when 화면이 숨겨짐 then 예전처럼 끝낸다', () => {
  // given
  const state = { calling: true, background: false };
  // when
  const ends = endsWhenHidden(state);
  // then
  assert.equal(ends, true);
  assert.equal(endsWhenHidden({ calling: false, background: false }), false);
});

test('given 앱 통화 when 듣기 시작·다시 듣기·멈춤 then 듣기마다 start(마이크 갱신) 하고 멈추면 stop 한 번', async () => {
  // given
  const plugin = fakeCallPlugin({ overlay: true });
  const bridge = createCallBridge(plugin, { hangUp: () => {}, screen: () => {} });
  // when
  await bridge.state('listening');
  await bridge.state('thinking');
  await bridge.state('speaking');
  await bridge.state('listening');
  const during = bridge.isActive();
  await bridge.state('idle');
  await bridge.state('idle');
  // then
  assert.equal(during, true);
  assert.deepEqual(plugin.calls, ['start', 'start', 'stop']);
  assert.equal(bridge.isActive(), false);
});

test('given 통화 중 when 알림 또는 떠 있는 코디의 「끝내기」(hangup 이벤트) then 통화를 끝낸다', async () => {
  // given
  const plugin = fakeCallPlugin();
  let hungUp = 0;
  const bridge = createCallBridge(plugin, { hangUp: () => { hungUp++; }, screen: () => {} });
  await bridge.state('listening');
  // when
  plugin.listeners.hangup();
  // then
  assert.equal(hungUp, 1);
});

test('given 통화가 끝난 뒤 when 늦게 온 끝내기·화면 이벤트 then 무시한다', async () => {
  // given
  const plugin = fakeCallPlugin();
  let hungUp = 0, screens = 0;
  const bridge = createCallBridge(plugin, { hangUp: () => { hungUp++; }, screen: () => { screens++; } });
  await bridge.state('listening');
  await bridge.state('idle');
  // when
  plugin.listeners.hangup();
  plugin.listeners.screen({ image: 'AAAA', mime: 'image/jpeg' });
  // then
  assert.equal(hungUp, 0);
  assert.equal(screens, 0);
});

test('given 통화 중 when 떠 있는 코디의 「화면 보여주기」 한 장(screen 이벤트) then 화면 처리로 넘긴다', async () => {
  // given
  const plugin = fakeCallPlugin();
  const received = [];
  const bridge = createCallBridge(plugin, { hangUp: () => {}, screen: event => received.push(event) });
  await bridge.state('listening');
  // when
  plugin.listeners.screen({ image: 'AAAA', mime: 'image/jpeg' });
  plugin.listeners.screen({ mime: 'image/jpeg' });
  // then
  assert.equal(received.length, 1);
  assert.equal(received[0].image, 'AAAA');
});

test('given 앱이 보낸 JPEG Base64 when 사진 파일로 then 입력창에 붙일 jpeg 파일', async () => {
  // given
  const image = Buffer.from([0xff, 0xd8, 0xff, 0xd9]).toString('base64');
  // when
  const file = screenFile(image, 'image/jpeg', 1700000000000);
  // then
  assert.equal(file.name, 'screen-1700000000000.jpg');
  assert.equal(file.type, 'image/jpeg');
  assert.deepEqual([...new Uint8Array(await file.arrayBuffer())], [0xff, 0xd8, 0xff, 0xd9]);
  assert.equal(screenFile(''), null);
});

test('given 처음 통화·떠 있는 코디 권한 없음 when 설명에 동의 then 설정을 열고 통화는 돌아와서 시작', async () => {
  // given
  const plugin = fakeCallPlugin({ overlay: false });
  let asked = false, shown = '';
  const bridge = createCallBridge(plugin, { hangUp: () => {}, screen: () => {},
    asked: () => asked, remember: () => { asked = true; }, confirm: text => { shown = text; return true; } });
  // when
  const startNow = await bridge.prepare();
  const second = await bridge.prepare();
  // then
  assert.equal(startNow, false);
  assert.equal(second, true);
  assert.equal(shown, overlayQuestion);
  assert.match(shown, /켜지 않아도 통화는 알림으로 계속됩니다/);
  assert.deepEqual(plugin.calls, ['overlayStatus', 'openOverlaySettings']);
});

test('given 처음 통화 when 떠 있는 코디 설명을 거절 then 다시 묻지 않고 바로 통화', async () => {
  // given
  const plugin = fakeCallPlugin({ overlay: false });
  let asked = false;
  const bridge = createCallBridge(plugin, { hangUp: () => {}, screen: () => {},
    asked: () => asked, remember: () => { asked = true; }, confirm: () => false });
  // when
  const startNow = await bridge.prepare();
  // then
  assert.equal(startNow, true);
  assert.equal(asked, true);
  assert.deepEqual(plugin.calls, ['overlayStatus']);
});

test('given 브라우저(앱 플러그인 없음) when 통화 상태 바뀜 then 아무것도 하지 않고 바로 시작', async () => {
  // given
  const bridge = createCallBridge(null, { hangUp: () => {}, screen: () => {} });
  // when
  const startNow = await bridge.prepare();
  await bridge.state('listening');
  // then
  assert.equal(startNow, true);
  assert.equal(bridge.available, false);
  assert.equal(bridge.isActive(), false);
});

const { bubbleStep, createHelperBubble } = require('../../main/resources/static/js/codi_voice_talk.js');

test('given 통화·화면 숨김·떠 있는 코디 상태 when 다음 할 일을 정하면 then 통화 중 숨으면 띄우고, 돌아오면 기억만 지우고, 끝나면 거둔다', () => {
  // given / when / then
  assert.equal(bubbleStep({ calling: true, hidden: true, shown: false, ownBubble: false }), 'show');
  assert.equal(bubbleStep({ calling: true, hidden: true, shown: false, ownBubble: true }), 'hide'); // 코디 자신의 것이 뜸 → 남은 도우미 것은 거둔다
  assert.equal(bubbleStep({ calling: true, hidden: true, shown: true, ownBubble: false }), null);
  assert.equal(bubbleStep({ calling: true, hidden: false, shown: true }), 'forget'); // 돌아오면 도우미가 스스로 숨긴다
  assert.equal(bubbleStep({ calling: false, hidden: true, shown: true }), 'hide');
  assert.equal(bubbleStep({ calling: false, hidden: true, shown: false }), null);
  assert.equal(bubbleStep({ calling: true, hidden: false, shown: false }), null);
});

test('given 도우미 플러그인 when 통화 중 다른 앱으로 갔다 돌아오고 다시 갔다가 통화가 끝나면 then 갈 때마다 띄우고 끝날 때만 거둔다', async () => {
  // given
  const calls = [];
  const plugin = { showBubble: async arg => { calls.push(['show', arg.reason]); return { sent: true }; },
    hideBubble: async () => { calls.push(['hide']); return { sent: true }; } };
  const bubble = createHelperBubble(plugin);
  // when
  await bubble.sync({ calling: true, hidden: true });
  await bubble.sync({ calling: true, hidden: true });
  const shownWhileAway = bubble.isShown();
  await bubble.sync({ calling: true, hidden: false });
  const shownAtHome = bubble.isShown();
  await bubble.sync({ calling: true, hidden: true });
  await bubble.sync({ calling: false, hidden: true });
  // then
  assert.equal(shownWhileAway, true);
  assert.equal(shownAtHome, false);
  assert.deepEqual(calls, [['show', 'call'], ['show', 'call'], ['hide']]);
  assert.equal(bubble.isShown(), false);
});

test('given 도우미가 없거나(보내지 못함) 코디 자신의 떠 있는 코디가 뜰 때 when 통화 중 숨으면 then 도우미에게 띄우라고 하지 않고, 코디 것이 뜨면 남은 도우미 것만 거둔다', async () => {
  // given
  const calls = [];
  const missing = { showBubble: async () => { calls.push('show'); return { sent: false }; }, hideBubble: async () => { calls.push('hide'); } };
  const own = { showBubble: async () => { calls.push('own-show'); return { sent: true }; }, hideBubble: async () => { calls.push('own-hide'); } };
  // when
  const a = createHelperBubble(missing);
  await a.sync({ calling: true, hidden: true });
  await a.sync({ calling: false, hidden: false });
  const b = createHelperBubble(own, { ownBubble: async () => true });
  await b.sync({ calling: true, hidden: true });
  await b.sync({ calling: true, hidden: false });
  // then
  assert.deepEqual(calls, ['show', 'own-hide']);
});

test('given 오래된 코디 앱(showBubble 없음)·브라우저 when 동기화하면 then 아무것도 하지 않는다', async () => {
  // given
  const old = createHelperBubble({ status: async () => ({}) });
  const web = createHelperBubble(null);
  // when
  const a = await old.sync({ calling: true, hidden: true });
  const b = await web.sync({ calling: true, hidden: true });
  // then
  assert.equal(old.available, false);
  assert.equal(web.available, false);
  assert.equal(a, null);
  assert.equal(b, null);
});

test('given 코디 답 when speechParts then 첫 문장을 따로 떼어 먼저 읽고, 짧은 첫마디·문장 끝 없는 글은 나누지 않는다', () => {
  // given
  const { speechParts } = require('../../main/resources/static/js/codi_voice_talk.js');
  // when / then
  assert.deepEqual(speechParts('내일 오후 3시 상담을 잡았어요. 학부모님께 보낼 안내 문구도 만들어 둘까요?'),
    ['내일 오후 3시 상담을 잡았어요.', '학부모님께 보낼 안내 문구도 만들어 둘까요?']);
  assert.deepEqual(speechParts('네. 바로 확인했어요. 출석 3명, 결석 1명입니다.'),
    ['네. 바로 확인했어요.', '출석 3명, 결석 1명입니다.']);
  assert.deepEqual(speechParts('**오늘** 할 일은 두 가지예요'), ['오늘 할 일은 두 가지예요']);
  assert.deepEqual(speechParts('끝났어요.'), ['끝났어요.']);
  assert.deepEqual(speechParts('   '), []);
});

test('given 지난 통화에서 듣고 못 보낸 말 when 전화 버튼을 누르면 then 막지 않고, 직접 쓴 글은 그대로 막는다', () => {
  // given
  const leftover = { signedIn: true, dictating: false, draft: '어 지도 화면이 열리는데', voiceDraft: true };
  const typed = { signedIn: true, dictating: false, draft: '직접 쓴 글', voiceDraft: false };
  // when
  const leftoverReason = talkBlockedReason(leftover);
  const typedReason = talkBlockedReason(typed);
  // then
  assert.equal(leftoverReason, '');
  assert.match(typedReason, /입력창의 글/);
});

test('given 둘째 문장 목소리 만들기 실패 when playParts then 첫 문장 뒤 남은 글을 기본 목소리로 이어 읽는다', async () => {
  // given
  const { playParts } = require('../../main/resources/static/js/codi_voice_talk.js');
  const played = [], spoken = [];
  const clip = async part => { if (part.startsWith('둘째')) throw new Error('tts 502'); return { url: 'u:' + part }; };
  // when
  await playParts(['첫 문장입니다.', '둘째 문장과 나머지.'], { clip, play: async url => { played.push(url); },
    fallback: async text => { spoken.push(text); }, aborted: () => false });
  // then
  assert.deepEqual(played, ['u:첫 문장입니다.']);
  assert.deepEqual(spoken, ['둘째 문장과 나머지.']);
});

test('given 재생이 막힘 when playParts then 그 덩어리부터 기본 목소리로 읽고, 멈춘 뒤에는 읽지 않는다', async () => {
  // given
  const { playParts } = require('../../main/resources/static/js/codi_voice_talk.js');
  const spoken = [];
  const clip = async part => ({ url: part });
  // when
  await playParts(['하나.', '둘.'], { clip, play: async () => { throw new Error('play'); },
    fallback: async text => { spoken.push(text); }, aborted: () => false });
  const stopped = [];
  await playParts(['하나.', '둘.'], { clip, play: async () => { throw new Error('play'); },
    fallback: async text => { stopped.push(text); }, aborted: () => true });
  // then
  assert.deepEqual(spoken, ['하나. 둘.']);
  assert.deepEqual(stopped, []);
});

test('given 다른 앱에서 통화 중 when 떠 있는 코디·알림의 「말 보내기」(send 이벤트) then 지금 차례를 끝내 보낸다', async () => {
  // given
  const plugin = fakeCallPlugin();
  let sent = 0;
  const bridge = createCallBridge(plugin, { hangUp: () => {}, screen: () => {}, send: () => { sent++; } });
  await bridge.state('listening');
  // when
  plugin.listeners.send();
  // then
  assert.equal(sent, 1);
});

test('given 통화가 끝난 뒤 when 늦게 온 「말 보내기」 then 무시한다', async () => {
  // given
  const plugin = fakeCallPlugin();
  let sent = 0;
  const bridge = createCallBridge(plugin, { hangUp: () => {}, screen: () => {}, send: () => { sent++; } });
  await bridge.state('listening');
  await bridge.state('idle');
  // when
  plugin.listeners.send();
  // then
  assert.equal(sent, 0);
});

test('given 전화 중 보통 차례 when 같이 듣기로 바꾸면 then 그 차례를 끊고 받아 적힌 말은 첫 줄로 남긴다', () => {
  // given
  const { meetingSwitch } = require('../../main/resources/static/js/codi_voice_talk.js');
  // when
  const change = meetingSwitch({ cancel() {} }, '  겨울방학 특강   상담입니다 ');
  // then
  assert.deepEqual(change, { cancelTurn: true, line: '겨울방학 특강 상담입니다' });
});

test('given 이미 줄 단위 듣기 차례 when 같이 듣기로 바꾸면 then 끊지 않는다', () => {
  // given
  const { meetingSwitch } = require('../../main/resources/static/js/codi_voice_talk.js');
  // when / then
  assert.deepEqual(meetingSwitch({ meeting: true, cancel() {} }, '무엇'), { cancelTurn: false, line: '' });
  assert.deepEqual(meetingSwitch(null, ''), { cancelTurn: false, line: '' });
});

test('given 보통 차례인데 입력창이 비었으면 when 바꾸면 then 끊기만 하고 줄은 없다', () => {
  // given
  const { meetingSwitch } = require('../../main/resources/static/js/codi_voice_talk.js');
  // when / then
  assert.deepEqual(meetingSwitch({ cancel() {} }, '   '), { cancelTurn: true, line: '' });
});
