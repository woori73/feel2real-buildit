const { test } = require('node:test');
const assert = require('node:assert/strict');
const { speechJoin, transcribeKeeping, insertTranscript, createRecording, createNativeRecording, nativeTurn, meetingStream, wakeAt, transcribe, voiceError, createTurnDetector, recordTurn, recorderType,
  unsupported, permissionDenied, failed, switchedOff } = require('../../main/resources/static/js/codi_voice_input.js');

const tick = () => new Promise(resolve => setImmediate(resolve));

// 가짜 마이크·녹음기: 녹음기가 1초마다 소리 토막을 내놓는 것을 흉내 낸다.
function fakeMedia() {
  const tracks = [];
  const media = { opened: 0, stopped: 0, recorders: [] };
  media.getStream = async () => {
    media.opened++;
    const track = { stop: () => { media.stopped++; } };
    tracks.push(track);
    return { getTracks: () => [track] };
  };
  media.Recorder = class {
    static isTypeSupported(type) { return type === 'audio/webm;codecs=opus'; }
    constructor(stream, options) { this.mimeType = options?.mimeType || ''; media.recorders.push(this); }
    start() { this.state = 'recording'; }
    speak(text) { this.ondataavailable({ data: new Blob([text], { type: this.mimeType }) }); }
    stop() { this.state = 'inactive'; this.onstop?.(); }
  };
  return media;
}

test('given 선택 영역·기존 입력 when 받아쓴 글 삽입 then 앞뒤 입력은 그대로·글자 수 상한 없음', () => {
  // given
  const draft = { value: '앞말뒷말', start: 2, end: 2 };
  const long = '가'.repeat(20000);
  // when
  const value = insertTranscript(draft, long);
  // then
  assert.equal(value, '앞말 ' + long + ' 뒷말');
  assert.equal(insertTranscript(draft, '  '), null);
});

test('given 30단어가 넘는 긴 말 when 녹음 후 멈춤 then 쉼마다 나뉜 소리 토막이 빠짐없이 한 녹음으로 모인다', async () => {
  // given
  const media = fakeMedia();
  const recording = createRecording(media);
  await recording.start();
  const parts = ['내일 오후 세 시에 ', '김 선생님 반 수업을 네 시로 옮기고 ', '학부모님들께 안내 문자 보낼 준비해 줘 ', '그리고 지난주 결석한 학생들 보강 일정도 같이 정리해서 보여 줘'];
  // when
  for (const part of parts) media.recorders[0].speak(part);
  const blob = await recording.stop();
  // then
  assert.equal(await blob.text(), parts.join(''));
  assert.equal(blob.type, 'audio/webm;codecs=opus');
  assert.equal(media.stopped, 1); // 마이크 반납
});

test('given 녹음 중 when 취소 then 녹음을 버리고 마이크를 반납한다', async () => {
  // given
  const media = fakeMedia();
  const recording = createRecording(media);
  await recording.start();
  media.recorders[0].speak('지울 말');
  // when
  recording.cancel();
  // then
  assert.equal(media.stopped, 1);
  assert.equal(await recording.stop(), null);
});

test('given 녹음 한 번 when 받아쓰기 then 녹음 전체를 서버에 한 번 보내고 글 전체를 받는다', async () => {
  // given
  const sent = [];
  const blob = new Blob(['소리'], { type: 'audio/webm;codecs=opus' });
  const fetchImpl = async (url, init) => { sent.push({ url, init }); return { ok: true, json: async () => ({ text: ' 긴 말 전체 ' }) }; };
  // when
  const text = await transcribe(blob, fetchImpl);
  // then
  assert.equal(text, '긴 말 전체');
  assert.equal(sent.length, 1);
  assert.equal(sent[0].url, '/api/codi/dictation');
  assert.equal(sent[0].init.headers['Content-Type'], 'audio/webm;codecs=opus');
  assert.equal(sent[0].init.body, blob);
});

test('given 서버·마이크 오류 when 안내 then 한 줄 안내로 바꾼다', async () => {
  // given
  const off = async () => ({ ok: false, status: 503 });
  // when
  const error = await transcribe(new Blob(['x']), off).catch(e => e);
  // then
  assert.equal(voiceError(error), switchedOff);
  assert.equal(voiceError({ name: 'NotAllowedError' }), permissionDenied);
  assert.equal(voiceError({ name: 'NotFoundError' }), unsupported);
  assert.equal(voiceError(new Error('dictation 502')), failed);
});

test('given 지원 형식 when 녹음 형식 고르기 then opus webm 우선, 모르면 기본', () => {
  // given / when / then
  assert.equal(recorderType({ isTypeSupported: () => true }), 'audio/webm;codecs=opus');
  assert.equal(recorderType({ isTypeSupported: type => type === 'audio/mp4' }), 'audio/mp4');
  assert.equal(recorderType(null), '');
});

test('given 전화 차례 when 말 중간에 짧게 쉬며 길게 말하면 then 끊지 않고, 말 뒤 조용해야 끝난다', () => {
  // given
  const turn = createTurnDetector({ quietMs: 1500 });
  const quiet = 0.005, voice = 0.2;
  // when: 처음 조용함 3초 → 말 → 1초 쉼 → 말 20초 → 조용함
  const ends = [];
  for (let i = 0; i < 30; i++) ends.push(turn.frame(quiet));
  for (let i = 0; i < 20; i++) ends.push(turn.frame(voice));
  for (let i = 0; i < 10; i++) ends.push(turn.frame(quiet));
  for (let i = 0; i < 200; i++) ends.push(turn.frame(voice));
  const beforeEnd = ends.some(Boolean);
  let end = -1;
  for (let i = 0; i < 20 && end < 0; i++) if (turn.frame(quiet)) end = i;
  // then
  assert.equal(beforeEnd, false);
  assert.equal(end, 14); // 1.5초(15토막) 조용하면 끝
});

test('given 전화 차례 녹음 when 말한 뒤 조용해지면 then 녹음 전체를 돌려주고 마이크·소리 분석을 닫는다', async () => {
  // given
  const media = fakeMedia();
  let levels = [0.3, 0.3, 0, 0], tickFn = null, closed = 0, cleared = 0;
  const Context = class {
    createAnalyser() { return { fftSize: 4, getFloatTimeDomainData: out => out.fill(levels.shift() ?? 0) }; }
    createMediaStreamSource() { return { connect() {} }; }
    close() { closed++; }
  };
  const turn = recordTurn({ ...media, Context, every: fn => { tickFn = fn; return 1; }, unevery: () => { cleared++; }, quietMs: 200 });
  await tick();
  media.recorders[0].speak('한 차례의 긴 말 전체');
  // when
  for (let i = 0; i < 4; i++) tickFn();
  const blob = await turn.result;
  // then
  assert.equal(await blob.text(), '한 차례의 긴 말 전체');
  assert.equal(closed, 1); assert.equal(cleared, 1); assert.equal(media.stopped, 1);
});

test('given 전화 차례 녹음 중 when 전화를 끊으면 then 녹음 없이 끝나고 마이크를 반납한다', async () => {
  // given
  const media = fakeMedia();
  const Context = class {
    createAnalyser() { return { fftSize: 4, getFloatTimeDomainData: out => out.fill(0) }; }
    createMediaStreamSource() { return { connect() {} }; }
    close() {}
  };
  const turn = recordTurn({ ...media, Context, every: () => 1, unevery: () => {} });
  await tick();
  // when
  turn.cancel();
  // then
  assert.equal(await turn.result, null);
  assert.equal(media.stopped, 1);
});

test('given 마이크 권한 거부 when 전화 차례 녹음 then 오류로 끝난다', async () => {
  // given
  const denied = Object.assign(new Error('denied'), { name: 'NotAllowedError' });
  // when
  const turn = recordTurn({ getStream: async () => { throw denied; }, Recorder: fakeMedia().Recorder, Context: class {} });
  // then
  await assert.rejects(turn.result, error => voiceError(error) === permissionDenied);
});

// 0.4.25 이하 앱의 네이티브 받아쓰기 녹음(DictationRecorder)을 흉내 낸다: 인식기를 켜면 녹음이 시작되고,
// 인식기 회차가 끝나도 녹음은 이어지며, takeRecording이 그동안의 소리 전체를 WAV(base64)로 한 번 준다.
function fakeNativePlugin({ runs = [], recording = true } = {}) {
  const plugin = { starts: [], stops: 0, takes: 0, heard: '', pending: null };
  plugin.available = async () => ({ available: true, recording });
  plugin.checkPermissions = async () => ({ speechRecognition: 'granted' });
  plugin.requestPermissions = async () => ({ speechRecognition: 'granted' });
  plugin.start = options => {
    plugin.starts.push(options);
    const run = runs.shift();
    if (run) return run();
    return new Promise((resolve, reject) => { plugin.pending = { resolve, reject }; });
  };
  plugin.stop = async () => { plugin.stops++; plugin.pending?.reject(new Error('CANCELLED')); plugin.pending = null; };
  plugin.takeRecording = async () => {
    plugin.takes++;
    const audio = plugin.heard; plugin.heard = '';
    return audio ? { audio: Buffer.from(audio).toString('base64'), mime: 'audio/wav' } : {};
  };
  return plugin;
}

test('given 브라우저 녹음 권한이 없는 지금 앱 when 마이크 받아쓰기 then 네이티브 녹음 전체를 WAV 하나로 돌려주고 인식기 글은 쓰지 않는다', async () => {
  // given
  const plugin = fakeNativePlugin();
  const recording = createNativeRecording(plugin);
  await recording.start();
  plugin.heard = 'RIFF 긴 말 전체(쉼 포함 40단어)';
  // when
  const blob = await recording.stop();
  // then
  assert.equal(await blob.text(), 'RIFF 긴 말 전체(쉼 포함 40단어)');
  assert.equal(blob.type, 'audio/wav');
  assert.equal(plugin.starts.length, 1);
  assert.equal(plugin.starts[0].record, true);
  assert.equal(plugin.starts[0].segmented, true);
});

test('given 네이티브 녹음이 없는 휴대폰 when 마이크 받아쓰기 then 시작하지 않고 쓸 수 없다고 알린다', async () => {
  // given
  const plugin = fakeNativePlugin({ recording: false });
  // when
  const error = await createNativeRecording(plugin).start().catch(e => e);
  // then
  assert.equal(voiceError(error), unsupported);
  assert.equal(plugin.starts.length, 0);
});

test('given 지금 앱의 전화 차례 when 말 없는 회차 뒤 말이 끝나면 then 빈 회차 녹음은 버리고 말한 회차 녹음 전체를 돌려준다', async () => {
  // given
  let plugin;
  const runs = [
    async () => { plugin.heard = '잡음'; throw new Error('No speech input'); },
    async () => { plugin.heard = 'RIFF 한 차례 긴 말'; return { matches: ['인식기의 글'] }; }
  ];
  plugin = fakeNativePlugin({ runs });
  let clock = 0;
  // when
  const turn = nativeTurn(plugin, { pause: async () => {}, now: () => (clock += 2000) });
  const blob = await turn.result;
  // then
  assert.equal(await blob.text(), 'RIFF 한 차례 긴 말');
  assert.equal(plugin.starts.length, 2);
});

test('given 지금 앱의 전화 차례 when 녹음이 비면(인식기가 마이크를 가져감) then 그 회차 인식기의 최종 글 하나를 쓴다', async () => {
  // given
  const plugin = fakeNativePlugin({ runs: [async () => ({ matches: ['내일 수업 옮겨 줘'] })] });
  // when
  const got = await nativeTurn(plugin, { pause: async () => {} }).result;
  // then
  assert.deepEqual(got, { text: '내일 수업 옮겨 줘' });
});

test('given 지금 앱의 전화 듣는 중 when 전화를 끊으면 then 녹음 없이 끝나고 인식기를 멈춘다', async () => {
  // given
  const plugin = fakeNativePlugin();
  const turn = nativeTurn(plugin, { pause: async () => {} });
  await tick(); await tick();
  const stopsBefore = plugin.stops;
  // when
  turn.cancel();
  // then
  assert.equal(await turn.result, null);
  await tick();
  assert.ok(plugin.stops > stopsBefore);
});

test('given 서버가 거절한 받아쓰기 when 오류 한 줄 then 상태 번호를 붙인다', () => {
  // given
  const error = Object.assign(new Error('dictation 415'), { status: 415 });
  // when
  const line = voiceError(error);
  // then
  assert.equal(line, failed + ' (415)');
});

test('given 시끄러워 조용함을 못 알아채는 전화 차례 when ↑ 로 차례를 끝내면 then 그때까지의 녹음 전체를 돌려주고 소리 분석을 닫는다', async () => {
  // given: 소리가 계속 커서(0.3) 스스로는 끝나지 않는다
  const media = fakeMedia();
  let tickFn = null, closed = 0, cleared = 0;
  const Context = class {
    createAnalyser() { return { fftSize: 4, getFloatTimeDomainData: out => out.fill(0.3) }; }
    createMediaStreamSource() { return { connect() {} }; }
    close() { closed++; }
  };
  const turn = recordTurn({ ...media, Context, every: fn => { tickFn = fn; return 1; }, unevery: () => { cleared++; }, quietMs: 200 });
  await tick();
  media.recorders[0].speak('시끄러운 곳에서 한 말');
  for (let i = 0; i < 50; i++) tickFn();
  // when
  turn.finish();
  const blob = await turn.result;
  // then
  assert.equal(await blob.text(), '시끄러운 곳에서 한 말');
  assert.equal(closed, 1); assert.equal(cleared, 1); assert.equal(media.stopped, 1);
});

test('given 멈춘 상태로 만들어진 소리 분석기 when 전화 차례 녹음을 시작하면 then 분석기를 깨운다', async () => {
  // given
  const media = fakeMedia();
  let resumed = 0;
  const Context = class {
    constructor() { this.state = 'suspended'; }
    resume() { resumed++; return Promise.resolve(); }
    createAnalyser() { return { fftSize: 4, getFloatTimeDomainData: out => out.fill(0) }; }
    createMediaStreamSource() { return { connect() {} }; }
    close() {}
  };
  // when
  const turn = recordTurn({ ...media, Context, every: () => 1, unevery: () => {} });
  await tick();
  // then
  assert.equal(resumed, 1);
  turn.cancel();
});

test('given 지금 앱의 전화 듣는 중(인식기가 말 끝을 못 알아챔) when ↑ 로 차례를 끝내면 then 그때까지의 네이티브 녹음을 돌려준다', async () => {
  // given
  const plugin = fakeNativePlugin();
  const turn = nativeTurn(plugin, { pause: async () => {} });
  await tick(); await tick();
  plugin.heard = 'RIFF 끝을 못 알아챈 말';
  // when
  turn.finish();
  const blob = await turn.result;
  // then
  assert.equal(await blob.text(), 'RIFF 끝을 못 알아챈 말');
});

test('given 코디 앱의 전화 듣는 중 when 인식기가 말하는 도중 글을 알아들으면 then 그 글을 바로 보여 주고, 차례가 끝나면 더는 보이지 않는다', async () => {
  // given
  const plugin = fakeNativePlugin();
  let partial = null, removed = 0;
  plugin.addListener = async (name, callback) => { if (name === 'partialResults') partial = callback; return { remove() { removed++; } }; };
  const shown = [];
  const turn = nativeTurn(plugin, { pause: async () => {}, onPartial: text => shown.push(text) });
  await tick(); await tick();
  // when
  partial({ matches: ['카카오톡 국민'] });
  partial({ matches: ['카카오톡 국민비서 열어 줘'] });
  plugin.heard = 'RIFF 카카오톡 국민비서 열어 줘';
  turn.finish();
  await turn.result;
  await tick();
  partial({ matches: ['늦게 온 글'] });
  // then
  assert.deepEqual(shown, ['카카오톡 국민', '카카오톡 국민비서 열어 줘']);
  assert.equal(removed, 1);
});

test('given 폴드6처럼 말 끝(최종 글)을 알려 주지 않는 인식기 when 알아들은 글이 1.8초 그대로면 then ↑ 없이 그때까지의 녹음 전체로 차례를 끝낸다', async () => {
  // given: 가짜 시계와 250ms 틱
  const plugin = fakeNativePlugin();
  let partial = null, tickFn = null, cleared = 0, t = 0;
  plugin.addListener = async (name, callback) => { if (name === 'partialResults') partial = callback; return { remove() {} }; };
  const turn = nativeTurn(plugin, { pause: async () => {}, now: () => t,
    every: fn => { tickFn = fn; return 1; }, unevery: () => { cleared++; } });
  await tick(); await tick();
  partial({ matches: ['내일 수업을'] });
  t += 900; tickFn();
  partial({ matches: ['내일 수업을 목요일로 옮겨 줘'] });
  plugin.heard = 'RIFF 내일 수업을 목요일로 옮겨 줘';
  // when: 글이 바뀐 뒤 1.8초 동안 그대로다
  t += 1000; tickFn();
  t += 800; tickFn();
  const blob = await turn.result;
  // then
  assert.equal(await blob.text(), 'RIFF 내일 수업을 목요일로 옮겨 줘');
  await tick();
  assert.equal(cleared, 1);
});

test('given 긴 말 도중 인식기가 빈 최종 글로 회차를 끝냄 when 이어서 말하고 차례가 끝나면 then 앞부분 녹음을 버리지 않고 말 전체를 돌려준다', async () => {
  // given: 첫 회차는 말을 알아들었지만 빈 최종 글로 끝난다
  let plugin;
  let partial = null;
  const runs = [async () => { partial({ matches: ['오늘 결석한 학생들'] }); plugin.heard = 'RIFF 앞부분'; return { matches: [''] }; }];
  plugin = fakeNativePlugin({ runs });
  plugin.addListener = async (name, callback) => { if (name === 'partialResults') partial = callback; return { remove() {} }; };
  plugin.takeRecording = async () => {
    plugin.takes++;
    return plugin.heard ? { audio: Buffer.from(plugin.heard).toString('base64'), mime: 'audio/wav' } : {};
  };
  const turn = nativeTurn(plugin, { pause: async () => {}, every: () => 1, unevery: () => {} });
  await tick(); await tick(); await tick(); await tick();
  // when: 다음 회차에서 뒷부분을 말하고 차례가 끝난다(녹음은 차례 내내 이어진다)
  const takesMidTurn = plugin.takes;
  plugin.heard = 'RIFF 앞부분 + 뒷부분';
  turn.finish();
  const blob = await turn.result;
  // then: 차례 시작 때 지난 녹음을 비운 것 말고는 빈 회차에서 녹음을 비우지 않았고, 다시 들었으며, 말 전체가 나온다
  assert.equal(takesMidTurn, 1);
  assert.equal(plugin.starts.length, 2);
  assert.equal(await blob.text(), 'RIFF 앞부분 + 뒷부분');
});

// ---------- 같이 듣기 듣기 흐름(meetingStream) ----------
// 가짜 인식기 + 가짜 시계: clock.go(ms)가 시간을 흘리며 250ms마다 줄 끊기 판단(tick)을 부른다.
function fakeMeeting(options = {}) {
  const plugin = fakeNativePlugin(options);
  const listeners = {};
  let removed = 0;
  plugin.addListener = (name, callback) => { listeners[name] = callback; return { remove() { removed++; } }; };
  const clock = { t: 0, tick: null, cleared: 0 };
  clock.go = ms => { for (let left = ms; left > 0; left -= 250) { clock.t += Math.min(250, left); clock.tick?.(); } };
  const shown = [];
  const stream = meetingStream(plugin, { every: fn => { clock.tick = fn; return 1; }, unevery: () => { clock.cleared++; },
    now: () => clock.t, pause: async () => {}, onPartial: text => shown.push(text) });
  const partial = text => listeners.partialResults({ matches: [text] });
  const segment = text => listeners.segmentResults({ matches: [text] });
  return { plugin, stream, clock, shown, partial, segment, removed: () => removed };
}

test('given 같이 듣기 when 듣기 시작 then 녹음 없이 쉼에도 이어지는 인식기 세션을 연다(전화 차례 설정과 다름)', async () => {
  // given
  const { plugin, stream } = fakeMeeting({ recording: false });
  // when
  await tick(); await tick();
  // then: 녹음기가 없는 앱이어도 시작하고, 녹음은 하지 않는다
  assert.equal(plugin.starts.length, 1);
  assert.equal(plugin.starts[0].record, undefined);
  assert.equal(plugin.starts[0].segmented, true);
  assert.equal(plugin.starts[0].partialResults, true);
  stream.close();
});

test('given 쉬지 않고 이어지는 말(중간 글만 계속) when 8초가 지나면 then 줄을 끊고 마지막 낱말은 다음 줄로 남긴다', async () => {
  // given
  const { stream, clock, partial } = fakeMeeting();
  await tick(); await tick();
  let line = null, cutAt = null;
  void stream.next().then(text => { line = text; cutAt = clock.t; });
  // when: 1초마다 낱말이 늘어나며 쉼이 없다
  const said = '수수료는 카드 결제 금액의 이 점 오 퍼센트이고 정산은 다음 날 됩니다'.split(' ');
  for (let i = 1; i <= said.length; i++) { partial(said.slice(0, i).join(' ')); clock.go(1000); await tick(); }
  // then: 8초째에 들은 8낱말 중 앞 7낱말이 한 줄
  assert.equal(line, said.slice(0, 7).join(' '));
  assert.equal(cutAt, 8000);
  // 이어서 쉬면 나머지가 다음 줄이 된다(앞줄과 겹치지 않음)
  clock.go(2000);
  assert.equal(await stream.next(), said.slice(7).join(' '));
  stream.close();
});

test('given 말하다 1.5초 쉼 when 줄 끊기 판단 then 그때까지 들은 말이 한 줄이 되고, 쉼 전에는 끊지 않는다', async () => {
  // given
  const { stream, clock, partial, shown } = fakeMeeting();
  await tick(); await tick();
  let line = null;
  void stream.next().then(text => { line = text; });
  partial('카드 단말기는');
  clock.go(500);
  partial('카드 단말기는 무료로 드립니다');
  // when: 1.25초까지는 줄이 없다
  clock.go(1250); await tick();
  assert.equal(line, null);
  clock.go(250); await tick();
  // then
  assert.equal(line, '카드 단말기는 무료로 드립니다');
  assert.deepEqual(shown.slice(0, 2), ['카드 단말기는', '카드 단말기는 무료로 드립니다']);
  assert.equal(shown.at(-1), '');
  stream.close();
});

test('given 최종 글이 빈 채 인식기 회차가 끝남 when 줄 끊기 then 마지막 중간 글을 버리지 않고 한 줄로 낸다', async () => {
  // given
  const { plugin, stream, clock, partial } = fakeMeeting();
  await tick(); await tick();
  const got = stream.next();
  partial('계약 기간은 일 년');
  // when: 인식기가 빈 최종 글로 끝나고(멀리서 들린 말) 다시 듣는다
  plugin.pending.resolve({ matches: [] });
  await tick(); await tick();
  clock.go(1500);
  // then
  assert.equal(await got, '계약 기간은 일 년');
  assert.equal(plugin.starts.length, 2);
  stream.close();
});

test('given 인식기가 쉼에서 구간 최종 글을 보냄 when 다음 구간 중간 글이 처음부터 다시 옴 then 앞 구간과 이어 한 줄로, 겹치지 않는다', async () => {
  // given
  const { stream, clock, partial, segment } = fakeMeeting();
  await tick(); await tick();
  const got = stream.next();
  partial('가맹점 수수료는');
  // when
  segment('가맹점 수수료는');
  partial('업종마다 달라요');
  clock.go(1500);
  // then
  assert.equal(await got, '가맹점 수수료는 업종마다 달라요');
  stream.close();
});

test('given 말이 이어지는 중 「코디야 …」 when 부름이 들리면 then 그 앞의 말은 바로 한 줄, 질문은 8초에 잘리지 않고 쉼에서 한 줄로', async () => {
  // given
  const { stream, clock, partial } = fakeMeeting();
  await tick(); await tick();
  partial('정산 주기는 매주입니다 코디야');
  // when
  const before = await stream.next();
  const ask = stream.next();
  const question = '코디야 이 조건이 우리 학원에 맞는지 다른 회사와 비교해서 짧게 알려 줘'.split(' ');
  for (let i = 2; i <= question.length; i++) { partial('정산 주기는 매주입니다 ' + question.slice(0, i).join(' ')); clock.go(1000); }
  clock.go(1500);
  // then
  assert.equal(before, '정산 주기는 매주입니다');
  assert.equal(await ask, question.join(' '));
  stream.close();
});

test('given 띄어 쓴 부름·오타 부름 when 부름 자리 찾기 then 코디 야·고디야·꼬디야를 찾고 다른 말은 아니다', () => {
  // given
  const cases = [['네', '코디', '야', '물어볼게'], ['고디야', '정리'], ['음', '꼬디야,', '이거'], ['코디네이터', '말씀'], ['코디', '앱']];
  // when
  const found = cases.map(wakeAt);
  // then
  assert.deepEqual(found, [1, 0, 1, -1, -1]);
});

test('given 같이 듣기 중 ↑ when 쉼을 기다리지 않고 누르면 then 지금까지 들은 말이 바로 한 줄이 된다', async () => {
  // given
  const { stream, partial } = fakeMeeting();
  await tick(); await tick();
  const got = stream.next();
  partial('잠깐 이것만');
  // when
  stream.flush();
  // then
  assert.equal(await got, '잠깐 이것만');
  stream.close();
});

test('given 같이 듣기 중 전화를 끊음 when 닫으면 then 듣던 말을 돌려주고 인식기·리스너·시계를 멈춘다', async () => {
  // given
  const { plugin, stream, clock, partial, removed } = fakeMeeting();
  await tick(); await tick();
  const waiting = stream.next();
  partial('마지막 한마디');
  const stopsBefore = plugin.stops;
  // when
  const rest = stream.close();
  // then
  assert.deepEqual(rest, ['마지막 한마디']);
  assert.equal(await waiting, '');
  assert.ok(plugin.stops > stopsBefore);
  assert.equal(removed(), 2);
  assert.equal(clock.cleared, 1);
});

test('given 같이 듣기 중 오래 조용함 when 1분이 지나면 then 빈 줄을 줘서 50분 멈춤을 잴 수 있게 한다', async () => {
  // given
  const { stream, clock } = fakeMeeting();
  await tick(); await tick();
  let line = null;
  void stream.next().then(text => { line = text; });
  // when
  clock.go(60000); await tick();
  // then
  assert.equal(line, '');
  stream.close();
});

test('given 평소 음성 대화(같이 듣기 아님) when 전화 차례 then 지금처럼 녹음하고 말 끝에서 끝나는 설정 그대로다', async () => {
  // given
  const plugin = fakeNativePlugin({ runs: [async () => ({ matches: ['내일 수업 옮겨 줘'] })] });
  // when
  const got = await nativeTurn(plugin, { pause: async () => {} }).result;
  // then
  assert.deepEqual(got, { text: '내일 수업 옮겨 줘' });
  assert.equal(plugin.starts[0].record, true);
  assert.equal(plugin.starts[0].segmented, undefined);
});

// ---------- 말하는 동안 알아들은 글 모으기(원장 실사용 2026-12-18 「길어지면 앞 부분은 없어짐」) ----------
test('given 길게 말하다 쉼 when 인식기가 다음 중간 글을 처음부터 다시 보내면 then 앞부분을 지우지 않고 이어 붙인다', () => {
  // given
  const join = speechJoin();
  join.partial('내일 오후 세 시');
  join.partial('내일 오후 세 시에 김 선생님 반 수업을');
  // when: 쉼 뒤 인식기가 새 회차를 시작한다
  join.partial('네 시로');
  join.partial('네 시로 옮겨 줘');
  // then
  assert.equal(join.text(), '내일 오후 세 시에 김 선생님 반 수업을 네 시로 옮겨 줘');
});

test('given 구간 최종 글을 받은 뒤 when 인식기가 같은 구간을 중간 글로 또 보내면 then 두 번 쓰지 않는다', () => {
  // given
  const join = speechJoin();
  join.partial('유튜브');
  join.final('유튜브 열어');
  // when
  join.partial('유튜브 열어');
  join.final('');
  // then
  assert.equal(join.text(), '유튜브 열어');
});

test('given 모은 글이 있음 when 인식기가 마지막에 전체 글을 한 번 더 주면 then 겹치지 않고 전체 글 하나다', () => {
  // given
  const join = speechJoin();
  join.final('오늘 결석한 학생들');
  // when
  join.final('오늘 결석한 학생들 보강 일정 정리해 줘');
  // then
  assert.equal(join.text(), '오늘 결석한 학생들 보강 일정 정리해 줘');
});

test('given 최종 글 없이 회차가 끝남(오류·끊김) when 모은 글 then 마지막 중간 글을 버리지 않는다', () => {
  // given
  const join = speechJoin();
  join.partial('유튜브 열어');
  // when
  join.final('');
  // then
  assert.equal(join.text(), '유튜브 열어');
});

test('given 모은 글 when 취소 then 비운다', () => {
  // given
  const join = speechJoin();
  join.final('지울 말');
  join.partial('이것도');
  // when
  join.clear();
  // then
  assert.equal(join.text(), '');
});

function listeningPlugin(options) {
  const plugin = fakeNativePlugin(options);
  const listeners = {};
  plugin.addListener = async (name, callback) => { listeners[name] = callback; return { remove() { delete listeners[name]; } }; };
  plugin.say = (name, text) => listeners[name]?.({ matches: [text] });
  return plugin;
}

test('given 코디 앱 마이크 받아쓰기 when 길게 말하며 구간이 나뉘면 then 말하는 동안 글이 앞부분부터 계속 쌓여 보인다', async () => {
  // given
  const plugin = listeningPlugin();
  const shown = [];
  const recording = createNativeRecording(plugin, { onPartial: text => shown.push(text), pause: async () => {} });
  await recording.start();
  await tick();
  // when
  plugin.say('partialResults', '내일 수업을');
  plugin.say('segmentResults', '내일 수업을 목요일로');
  plugin.say('partialResults', '옮기고 학부모님께');
  plugin.say('partialResults', '옮기고 학부모님께 알려 줘');
  // then
  assert.deepEqual(shown, ['내일 수업을', '내일 수업을 목요일로', '내일 수업을 목요일로 옮기고 학부모님께',
    '내일 수업을 목요일로 옮기고 학부모님께 알려 줘']);
  assert.equal(recording.heard(), '내일 수업을 목요일로 옮기고 학부모님께 알려 줘');
});

test('given 코디 앱 마이크 받아쓰기 when 인식기 세션이 쉼으로 끝나면 then 누른 동안 다시 듣고 앞 글은 그대로 둔다', async () => {
  // given
  const plugin = listeningPlugin();
  const recording = createNativeRecording(plugin, { pause: async () => {} });
  await recording.start();
  await tick();
  plugin.say('partialResults', '오늘 결석한 학생');
  // when: 첫 세션이 최종 글 없이 끝난다
  plugin.pending.resolve({ matches: [] });
  await tick(); await tick(); await tick();
  plugin.say('partialResults', '보강 일정');
  // then
  assert.equal(plugin.starts.length, 2);
  assert.equal(recording.heard(), '오늘 결석한 학생 보강 일정');
});

test('given 녹음이 빈 휴대폰(인식기가 마이크를 가져감) when 마이크를 다시 눌러 멈추면 then 「소리 없음」 대신 알아들은 글 전체를 준다', async () => {
  // given
  const plugin = listeningPlugin();
  const recording = createNativeRecording(plugin, { pause: async () => {} });
  await recording.start();
  await tick();
  plugin.say('segmentResults', '유튜브');
  plugin.say('partialResults', '열어');
  // when
  const got = await recording.stop();
  // then
  assert.deepEqual(got, { text: '유튜브 열어' });
});

test('given 녹음과 알아들은 글 when 멈추면 then 녹음에 그 글을 붙여 둔다', async () => {
  // given
  const plugin = listeningPlugin();
  const recording = createNativeRecording(plugin, { pause: async () => {} });
  await recording.start();
  await tick();
  plugin.say('partialResults', '카카오톡 열어');
  plugin.heard = 'RIFF 카카오톡 열어';
  // when
  const blob = await recording.stop();
  // then
  assert.equal(await blob.text(), 'RIFF 카카오톡 열어');
  assert.equal(blob.heard, '카카오톡 열어');
});

test('given 알아들은 글이 붙은 녹음 when 서버가 빈 글을 주거나 실패하면 then 알아들은 글을 쓰고, 그 글이 없으면 오류 그대로', async () => {
  // given
  const blob = Object.assign(new Blob(['RIFF'], { type: 'audio/wav' }), { heard: '유튜브 열어' });
  const empty = async () => ({ ok: true, json: async () => ({ text: '' }) });
  const broken = async () => ({ ok: false, status: 502 });
  const good = async () => ({ ok: true, json: async () => ({ text: '유튜브 열어 줘' }) });
  // when / then
  assert.equal(await transcribeKeeping(blob, empty), '유튜브 열어');
  assert.equal(await transcribeKeeping(blob, broken), '유튜브 열어');
  assert.equal(await transcribeKeeping(blob, good), '유튜브 열어 줘');
  await assert.rejects(transcribeKeeping(new Blob(['RIFF']), broken), error => error.status === 502);
});

test('given 전화 차례 중 인식기가 회차를 바꿔 중간 글을 처음부터 다시 보냄 when 녹음이 비어 글로 끝나면 then 앞부분까지 모두 준다', async () => {
  // given
  let plugin;
  const runs = [async () => { plugin.say('partialResults', '오늘 결석한 학생들'); return { matches: [''] }; },
    async () => { plugin.say('partialResults', '보강 일정 잡아 줘'); return { matches: ['보강 일정 잡아 줘'] }; }];
  plugin = listeningPlugin({ runs });
  const shown = [];
  // when
  const got = await nativeTurn(plugin, { pause: async () => {}, every: () => 1, unevery: () => {}, onPartial: text => shown.push(text) }).result;
  // then
  assert.deepEqual(got, { text: '오늘 결석한 학생들 보강 일정 잡아 줘' });
  assert.equal(shown.at(-1), '오늘 결석한 학생들 보강 일정 잡아 줘');
});

test('given 긴 말의 중간 글 when 인식기가 최종 글로 뒷부분만 주면 then 앞부분을 살려 이어 붙인다', () => {
  // given
  const join = speechJoin();
  join.partial('내일 오후 세 시에 김 선생님 반 수업을 네 시로 옮기고');
  // when
  join.final('학부모님께 알려 줘');
  // then
  assert.equal(join.text(), '내일 오후 세 시에 김 선생님 반 수업을 네 시로 옮기고 학부모님께 알려 줘');
});
