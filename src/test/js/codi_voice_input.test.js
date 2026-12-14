const { test } = require('node:test');
const assert = require('node:assert/strict');
const { insertTranscript, createRecording, transcribe, voiceError, createTurnDetector, recordTurn, recorderType,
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
