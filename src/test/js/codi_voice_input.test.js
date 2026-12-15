const { test } = require('node:test');
const assert = require('node:assert/strict');
const { insertTranscript, createRecording, createNativeRecording, nativeTurn, transcribe, voiceError, createTurnDetector, recordTurn, recorderType,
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
