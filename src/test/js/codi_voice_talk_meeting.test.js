const { test } = require('node:test');
const assert = require('node:assert/strict');
const { createTalkLoop, meetingStartCommand, wakeQuestion, wantsMeetingSummary, maskMeetingText, emptyMeeting,
  appendMeetingLine, fitLines, meetingQuestionMessage, meetingSummaryMessage, meetingRoute, meetingCardView,
  meetingSummaryRequest, meetingLiveText } = require('../../main/resources/static/js/codi_voice_talk.js');
const { meetingStream } = require('../../main/resources/static/js/codi_voice_input.js');

const tick = () => new Promise(resolve => setImmediate(resolve));
const at = (h, m) => new Date(2026, 11, 16, h, m);

test('given 담당님 오셨다는 말 when 같이 듣기 시작 판단 then 시작', () => {
  // given
  const said = ['코디야 KICC 이지톡페이 담당님 오셨는데 물어봐라', '손님 왔어 같이 들어 줘', '상담 기록해 줘', '같이 듣기 해 줘'];
  // when
  const results = said.map(meetingStartCommand);
  // then
  assert.deepEqual(results, [true, true, true, true]);
});

test('given 평소 말·같이 듣기 기록 메시지 when 시작 판단 then 시작 안 함', () => {
  // given
  const said = ['민수 3시에 왔어', '오늘 일정 알려 줘', '[같이 듣기 기록 10:00~10:05]\n10:00 담당님 오셨는데 물어봐'];
  // when
  const results = said.map(meetingStartCommand);
  // then
  assert.deepEqual(results, [false, false, false]);
});

test('given 코디야·고디야·코디, 로 시작하는 말 when 부름말 분리 then 질문만 남음', () => {
  // given
  const said = ['코디야 수수료가 얼마야?', '코디 야, 정산 주기 물어봐', '고디야 카톡 결제 돼?', '코디, 메모해', '코디야'];
  // when
  const results = said.map(wakeQuestion);
  // then
  assert.deepEqual(results, ['수수료가 얼마야?', '정산 주기 물어봐', '카톡 결제 돼?', '메모해', '']);
});

test('given 부름말이 없거나 중간에 있는 말 when 부름말 분리 then null', () => {
  // given
  const said = ['수수료는 2.5퍼센트입니다', '코디 앱에서도 됩니다', '그건 코디야 하고 물어보세요'];
  // when
  const results = said.map(wakeQuestion);
  // then
  assert.deepEqual(results, [null, null, null]);
});

test('given 같이 듣기 중 들은 말 when 갈 길 판단 then 기록·질문·정리', () => {
  // given
  const said = ['결제 링크는 카톡으로 갑니다', '코디야 결제선생이랑 차이가 뭐야', '코디야 정리해 줘'];
  // when
  const routes = said.map(meetingRoute);
  // then
  assert.deepEqual(routes, [{ kind: 'record' }, { kind: 'ask', question: '결제선생이랑 차이가 뭐야' },
    { kind: 'summary', question: '정리해 줘' }]);
  assert.equal(wantsMeetingSummary('지금까지 정리 좀'), true);
});

test('given 휴대폰·주민번호가 섞인 말 when 기록 then 가림', () => {
  // given
  const text = '제 번호는 010-1234-5678이고 900101-1234567 입니다';
  // when
  const masked = maskMeetingText(text);
  // then
  assert.equal(masked, '제 번호는 [전화번호 가림]이고 [주민번호 가림] 입니다');
});

test('given 빈 기록장 when 말 두 줄과 빈 말 기록 then 시각 붙은 두 줄', () => {
  // given
  let meeting = { ...emptyMeeting(), active: true };
  // when
  meeting = appendMeetingLine(meeting, '안녕하세요 KICC입니다', at(14, 5));
  meeting = appendMeetingLine(meeting, '   ', at(14, 6));
  meeting = appendMeetingLine(meeting, '수수료는\n카드 2.5%', at(14, 7));
  // then
  assert.deepEqual(meeting.lines, ['14:05 안녕하세요 KICC입니다', '14:07 수수료는 카드 2.5%']);
  assert.equal(meeting.active, true);
});

test('given 기록 세 줄 when 코디야 질문 then 새 줄과 질문을 함께 보내고 보낸 줄 표시', () => {
  // given
  const meeting = { ...emptyMeeting(), active: true, lines: ['14:05 가', '14:06 나', '14:08 다'], sent: 1 };
  // when
  const asked = meetingQuestionMessage(meeting, '수수료 비교해 줘');
  // then
  assert.equal(asked.message, '[같이 듣기 기록 14:06~14:08]\n14:06 나\n14:08 다\n\n[원장 질문] 수수료 비교해 줘');
  assert.equal(asked.meeting.sent, 3);
  assert.equal(meetingQuestionMessage(asked.meeting, '또?').message, '[같이 듣기 기록 — 새로 들은 말 없음]\n\n[원장 질문] 또?');
});

test('given 전체 기록 when 정리 요청 then 전체 기록과 기본 요청, 원장 말이 있으면 덧붙임', () => {
  // given
  const meeting = { ...emptyMeeting(), lines: ['14:05 가', '14:30 나'], sent: 2 };
  // when
  const plain = meetingSummaryMessage(meeting, '정리해 줘');
  const own = meetingSummaryMessage(meeting, '수수료 위주로 정리해 줘');
  // then
  assert.equal(plain, '[같이 듣기 전체 기록 14:05~14:30]\n14:05 가\n14:30 나\n\n[원장 요청] ' + meetingSummaryRequest);
  assert.match(own, /\[원장 요청\] 수수료 위주로 정리해 줘\n/);
});

test('given 상한보다 긴 기록 when 줄 맞추기 then 앞부분을 빼고 알림', () => {
  // given
  const lines = ['14:00 ' + 'a'.repeat(20), '14:01 ' + 'b'.repeat(20), '14:02 ' + 'c'.repeat(20)];
  // when
  const fitted = fitLines(lines, 60);
  // then
  assert.deepEqual(fitted, ['(앞부분 1줄은 길어서 뺐어요)', lines[1], lines[2]]);
  assert.deepEqual(fitLines(lines, 1000), lines);
});

test('given 기록 다섯 줄 when 카드 표시 then 마지막 세 줄과 줄 수', () => {
  // given
  const meeting = { ...emptyMeeting(), active: true, lines: ['1', '2', '3', '4', '5'] };
  // when
  const view = meetingCardView(meeting);
  // then
  assert.equal(view.title, '듣고 기록 중 · 5줄');
  assert.deepEqual(view.recent, ['3', '4', '5']);
});

test('given 같이 듣기 중 when 기록만 하는 차례(답 없음)와 빈 차례 then 멈추지 않고 계속 듣는다', async () => {
  // given
  const heard = ['담당자 말', '', '코디야 질문'], sent = [], spoken = [];
  let listening = true;
  const loop = createTalkLoop({
    listen: async () => { if (!heard.length) { loop.stop(); return ''; } return heard.shift(); },
    send: async text => { sent.push(text); return text.startsWith('코디야') ? '답입니다' : ''; },
    speak: async text => { spoken.push(text); },
    state: () => {}, message: () => {}, patient: () => listening
  });
  // when
  loop.start();
  for (let i = 0; i < 20; i++) await tick();
  // then
  assert.deepEqual(sent, ['담당자 말', '코디야 질문']);
  assert.deepEqual(spoken, ['답입니다']);
  listening = false;
});

test('given 같이 듣기 중 when 말소리 없는 차례가 49분 동안 이어지면 then 멈추지 않는다', async () => {
  // given: 빈 차례마다 1분씩 흐른다
  let clock = 0, turns = 0; const notices = [];
  const loop = createTalkLoop({
    listen: async () => { turns++; clock += 60 * 1000; if (turns >= 49) loop.stop(); return ''; },
    send: async () => '', speak: async () => {},
    state: () => {}, message: text => notices.push(text), patient: () => true, now: () => clock
  });
  // when
  loop.start();
  for (let i = 0; i < 120; i++) await tick();
  // then
  assert.equal(turns, 49);
  assert.deepEqual(notices, []);
});

test('given 같이 듣기 중 when 마지막 말소리 뒤 50분이 지나면 then 같이 듣기를 멈추고 알린다', async () => {
  // given
  let clock = 0; const notices = [];
  const loop = createTalkLoop({
    listen: async () => { clock += 10 * 60 * 1000; return ''; },
    send: async () => '', speak: async () => {},
    state: () => {}, message: text => notices.push(text), patient: () => true, now: () => clock
  });
  // when
  loop.start();
  for (let i = 0; i < 40; i++) await tick();
  // then
  assert.deepEqual(notices, ['50분 동안 말소리가 없어 같이 듣기를 멈췄습니다.']);
});

test('given 지금 듣는 말 when 카드에 보일 한 줄 then 전화번호를 가리고 길면 끝부분만, 없으면 빈칸', () => {
  // given
  const said = ['연락처는 010-1234-5678 입니다', '가'.repeat(100), '   '];
  // when
  const lines = said.map(text => meetingLiveText(text));
  // then
  assert.equal(lines[0], '… 연락처는 [전화번호 가림] 입니다');
  assert.equal(lines[1], '… ' + '가'.repeat(60));
  assert.equal(lines[2], '');
});

test('given 코디 앱 같이 듣기(줄 단위 듣기) when 쉼 없는 말 중간에 「코디야 …」 then 앞말은 기록, 질문은 쉼에서 바로 코디에게 간다', async () => {
  // given: 가짜 인식기와 가짜 시계
  const listeners = {}; let pending = null;
  const plugin = {
    available: async () => ({ available: true, recording: false }),
    checkPermissions: async () => ({ speechRecognition: 'granted' }),
    stop: async () => { pending?.reject(new Error('CANCELLED')); pending = null; },
    takeRecording: async () => ({}),
    start: () => new Promise((resolve, reject) => { pending = { resolve, reject }; }),
    addListener: (name, callback) => { listeners[name] = callback; return { remove() {} }; }
  };
  let t = 0, tickFn = null;
  const stream = meetingStream(plugin, { every: fn => { tickFn = fn; return 1; }, unevery: () => {}, now: () => t, pause: async () => {} });
  const recorded = [], asked = [];
  const loop = createTalkLoop({
    listen: () => stream.next(),
    send: async text => {
      const route = meetingRoute(text);
      if (route.kind === 'record') { recorded.push(text); return ''; }
      asked.push(route.question); loop.stop(); return '';
    },
    speak: async () => {}, state: () => {}, message: () => {}, patient: () => true, now: () => t
  });
  loop.start();
  await tick(); await tick(); await tick();
  // when: 1초마다 말이 늘어나고 중간에 코디를 부른 뒤 쉰다
  const said = '오늘 단말기 설치는 무료입니다 코디야 설치비 정말 무료인지 확인해 줘'.split(' ');
  for (let i = 1; i <= said.length; i++) {
    listeners.partialResults({ matches: [said.slice(0, i).join(' ')] });
    for (let k = 0; k < 4; k++) { t += 250; tickFn(); }
    await tick(); await tick();
  }
  for (let k = 0; k < 6; k++) { t += 250; tickFn(); }
  for (let i = 0; i < 10; i++) await tick();
  // then
  assert.deepEqual(recorded, ['오늘 단말기 설치는 무료입니다']);
  assert.deepEqual(asked, ['설치비 정말 무료인지 확인해 줘']);
  stream.close();
});
