const { test } = require('node:test');
const assert = require('node:assert/strict');
const { createVoiceInput, polishDictation } = require('../../main/resources/static/js/codi_voice_input.js');

const live = '풀 플렉시티와 연결이 되었다 티가 비서방에 글을 올리고 있다';
const server = '퍼플렉시티와 연결이 되었다. 퍼플렉시티가 비서방에 글을 올리고 있다.';

function box(value) {
  const writes = [];
  return { writes, readDraft: () => ({ value }), writeDraft: text => { value = text; writes.push(text); }, value: () => value };
}

test('given 녹음 있는 받아쓰기 when 다듬기 then 서버 글이 받아쓴 부분만 바꾸고 앞뒤 입력은 그대로', async () => {
  // given: the box had "메모:" before dictation and the live words after it
  const b = box('메모: ' + live), sent = [];
  const plugin = { takeRecording: async () => ({ audio: 'UklGRg==', mime: 'audio/wav' }) };
  // when
  const changed = await polishDictation({ plugin, draft: { value: '메모:', start: 3, end: 3 }, written: '메모: ' + live,
    readDraft: b.readDraft, writeDraft: b.writeDraft, maxLength: 1000,
    transcribe: async (audio, mime) => { sent.push([audio, mime]); return '  ' + server + ' '; } });
  // then
  assert.equal(changed, true);
  assert.equal(b.value(), '메모: ' + server);
  assert.deepEqual(sent, [['UklGRg==', 'audio/wav']]);
});

test('given 서버 답 전에 사용자가 고침 when 다듬기 then 사용자 글을 덮지 않음', async () => {
  // given
  const b = box(live);
  const plugin = { takeRecording: async () => ({ audio: 'UklGRg==' }) };
  // when
  const changed = await polishDictation({ plugin, draft: { value: '', start: 0, end: 0 }, written: live,
    readDraft: b.readDraft, writeDraft: b.writeDraft, maxLength: 1000,
    transcribe: async () => { b.writeDraft(live + ' 직접 고침'); return server; } });
  // then
  assert.equal(changed, false);
  assert.equal(b.value(), live + ' 직접 고침');
});

test('given 예전 앱·녹음 없음·서버 실패·빈 글 when 다듬기 then 실시간 글 그대로', async () => {
  // given
  const cases = [
    { plugin: {}, transcribe: async () => server },
    { plugin: { takeRecording: async () => ({}) }, transcribe: async () => server },
    { plugin: { takeRecording: async () => { throw new Error('not implemented'); } }, transcribe: async () => server },
    { plugin: { takeRecording: async () => ({ audio: 'UklGRg==' }) }, transcribe: async () => { throw new Error('502'); } },
    { plugin: { takeRecording: async () => ({ audio: 'UklGRg==' }) }, transcribe: async () => '   ' }
  ];
  for (const { plugin, transcribe } of cases) {
    const b = box(live);
    // when
    const changed = await polishDictation({ plugin, draft: { value: '', start: 0, end: 0 }, written: live,
      readDraft: b.readDraft, writeDraft: b.writeDraft, maxLength: 1000, transcribe });
    // then
    assert.equal(changed, false);
    assert.equal(b.value(), live);
    assert.equal(b.writes.length, 0);
  }
});

test('given 서버 글이 길이 제한을 넘음 when 다듬기 then 바꾸지 않음', async () => {
  // given
  const b = box(live);
  const plugin = { takeRecording: async () => ({ audio: 'UklGRg==' }) };
  // when
  const changed = await polishDictation({ plugin, draft: { value: '', start: 0, end: 0 }, written: live,
    readDraft: b.readDraft, writeDraft: b.writeDraft, maxLength: 10, transcribe: async () => server });
  // then
  assert.equal(changed, false);
  assert.equal(b.value(), live);
});

test('given 녹음 켠 받아쓰기 when 인식 시작 then 플러그인에 record 요청', async () => {
  // given
  const starts = [];
  const plugin = {
    available: async () => ({ available: true }),
    checkPermissions: async () => ({ speechRecognition: 'granted' }),
    addListener: async () => ({ remove: async () => {} }),
    start: options => { starts.push(options); return new Promise(() => {}); },
    stop: async () => {}
  };
  const controller = createVoiceInput({ plugin, record: true, maxLength: 1000, current: () => true,
    readDraft: () => ({ value: '', start: 0, end: 0 }), writeDraft: () => {}, state: () => {}, message: () => {},
    schedule: () => 0, unschedule: () => {} });
  // when
  void controller.start();
  await new Promise(resolve => setImmediate(resolve));
  // then
  assert.equal(starts.length, 1);
  assert.equal(starts[0].record, true);
  controller.cancel();
});
