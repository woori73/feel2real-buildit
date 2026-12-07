const { test } = require('node:test');
const assert = require('node:assert/strict');
const { createVoiceInput, insertTranscript, fallback } = require('../../main/resources/static/js/codi_voice_input.js');

function fixture(overrides = {}, options = {}) {
  let value = '기존 메모', done, fail, listener, current = true;
  const timers = new Map();
  const history = [], messages = [], writes = [], starts = [];
  let stops = 0, removed = 0;
  const plugin = {
    available: async () => ({ available: true }),
    checkPermissions: async () => ({ speechRecognition: 'granted' }),
    requestPermissions: async () => ({ speechRecognition: 'granted' }),
    addListener: async (_, callback) => { listener = callback; return { remove: async () => { removed++; } }; },
    start: options => { starts.push(options); return new Promise((resolve, reject) => { done = resolve; fail = reject; }); },
    stop: async () => { stops++; }, ...overrides
  };
  const controller = createVoiceInput({ plugin, current: () => current,
    readDraft: () => ({ value, start: value.length, end: value.length }),
    writeDraft: text => { value = text; writes.push(text); }, state: s => history.push(s), message: s => messages.push(s),
    schedule: (callback, ms) => { timers.set(ms, callback); return ms; }, unschedule: id => timers.delete(id), ...options });
  return { controller, history, messages, writes, starts, value: () => value, stops: () => stops, removed: () => removed,
    edit: text => { value = text; }, invalidate: () => { current = false; },
    result: matches => done({ matches }), fail: (error = 'not printed') => fail(new Error(error)), event: status => listener({ status }), timeout: (ms = 30000) => timers.get(ms)() };
}
const tick = () => new Promise(resolve => setImmediate(resolve));
async function started(f) { const promise = f.controller.start(); await new Promise(resolve => setImmediate(resolve)); return { promise }; }

test('given 선택 영역·기존 입력 when 전사 삽입 then 나머지 입력 보존·길이 제한', () => {
  // given / when / then
  assert.equal(insertTranscript({ value: '다음 기존 부탁', start: 3, end: 5 }, ['휴원 안내'], 2000), '다음 휴원 안내 부탁');
  assert.equal(insertTranscript({ value: '', start: 0, end: 0 }, ['  민수 결석했어  '], 2000), '민수 결석했어');
  assert.equal(insertTranscript({ value: 'a'.repeat(2000), start: 2000, end: 2000 }, ['추가'], 2000), null);
  assert.equal(insertTranscript({ value: '', start: 0, end: 0 }, [], 2000), null);
});
test('given 시스템 인식 when 최종 텍스트 then 입력만 채움·한국어·중간결과 미사용', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.event('stopped'); f.result(['민수 결석했어']); await tick();
  f.result(['아직 기록하지 말고']); await tick();
  f.controller.cancel(); f.result(['늦은 문장']); await promise;
  // then
  assert.equal(f.value(), '기존 메모 민수 결석했어 아직 기록하지 말고'); assert.equal(f.writes.length, 2);
  assert.equal(f.starts.length, 3);
  for (const options of f.starts) assert.deepEqual(options, { language: 'ko-KR', maxResults: 1, partialResults: false, popup: false });
  assert.ok(f.history.includes('converting')); assert.equal(f.removed(), 1); assert.equal(f.stops(), 1);
  assert.equal(f.controller.isRunning(), false);
});
test('given 권한 거부 when 마이크 then 앱 권한 안내·입력 보존·인식 미시작', async () => {
  // given
  const f = fixture({ checkPermissions: async () => ({ speechRecognition: 'denied' }), requestPermissions: async () => ({ speechRecognition: 'denied' }) });
  // when
  await f.controller.start();
  // then
  assert.equal(f.starts.length, 0); assert.deepEqual(f.messages, ['설정 → 앱 → 코디 → 권한에서 마이크를 허용해 주세요']); assert.equal(f.value(), '기존 메모');
});
test('given 최초 권한 when 인식을 재시작하면 then 권한 요청은 1회', async () => {
  // given
  let requests = 0;
  const f = fixture({ checkPermissions: async () => ({ speechRecognition: 'prompt' }), requestPermissions: async () => { requests++; return { speechRecognition: 'granted' }; } });
  // when
  const { promise } = await started(f); f.result(['확인']); await tick(); f.controller.cancel(); f.result([]); await promise;
  // then
  assert.equal(requests, 1); assert.equal(f.starts.length, 2);
});
test('given 미지원 when 마이크 then 안내·인식 호출 0', async () => {
  // given
  const f = fixture({ available: async () => ({ available: false }) });
  // when
  await f.controller.start();
  // then
  assert.equal(f.starts.length, 0); assert.equal(f.messages[0], '이 휴대폰에서 음성 인식을 찾지 못했습니다. 키보드 마이크를 써 주세요');
});
test('given 인식 중 when 취소 후 늦은 결과 then 입력 변경 0·리스너 제거', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.controller.cancel(); f.result(['학원 자료']); await promise;
  // then
  assert.deepEqual(f.writes, []); assert.equal(f.removed(), 1); assert.equal(f.stops(), 1);
});
test('given 인식 중 when 세션 무효화 then 늦은 전사 폐기', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.invalidate(); f.result(['학생 이름']); await promise;
  // then
  assert.deepEqual(f.writes, []); assert.deepEqual(f.messages, []);
});
test('given 인식 중 when 직접 타이핑 then 사용자가 수정한 원문 보존', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.edit('수정한 원문'); f.result(['음성 결과']); await promise;
  // then
  assert.equal(f.value(), '수정한 원문'); assert.deepEqual(f.writes, []); assert.match(f.messages[0], /입력 내용이 바뀌어/);
});
test('given 인식 오류 when 거절 then 원시 오류·전사 노출 없이 일반 안내', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.fail(); await tick(); f.fail(); await promise;
  // then
  assert.deepEqual(f.messages, [fallback]); assert.equal(f.stops(), 1); assert.equal(f.removed(), 1);
});
test('given 응답 없는 인식 when 시간 초과 then 중단·기존 입력 보존', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  f.timeout(); f.result(['늦은 결과']); await promise;
  // then
  assert.equal(f.stops(), 1); assert.deepEqual(f.writes, []); assert.match(f.messages[0], /시간이 끝났습니다/);
});
test('given 듣는 중 when 마이크 재탭 then 새 인식 없이 취소', async () => {
  // given
  const f = fixture(), { promise } = await started(f);
  // when
  await f.controller.start(); f.result(['늦은 결과']); await promise;
  // then
  assert.equal(f.starts.length, 1); assert.deepEqual(f.writes, []); assert.equal(f.controller.isRunning(), false);
});

test('given 브리지 또는 음성 기능이 없는 앱 when 마이크를 누르면 then 최신 앱 설치 안내', async () => {
  const messages = [];
  const voice = createVoiceInput({ plugin:null, current:() => true, readDraft:() => ({ value:'' }),
    state:() => {}, message:text => messages.push(text), writeDraft:() => assert.fail('unexpected transcript') });
  await voice.start();
  assert.deepEqual(messages, ['앱을 최신 버전으로 다시 설치해 주세요']);
});

test('given 권한 허용 후 회수 when 인식 시작이 거절되면 then 권한 설정 안내', async () => {
  const f = fixture({ start:async () => { throw Error('Missing permission'); } });
  await f.controller.start();
  assert.deepEqual(f.messages, ['설정 → 앱 → 코디 → 권한에서 마이크를 허용해 주세요']);
  assert.deepEqual(f.writes, []);
});

test('given 첫 실패 뒤 확정 문장 when 다시 두 번 연속 실패 then 문장을 보존하고 정지', async () => {
  const f = fixture(), { promise } = await started(f);
  f.fail('No match'); await tick(); f.result(['첫 문장']); await tick();
  f.result([]); await tick(); f.fail('No speech input'); await promise;
  assert.equal(f.value(), '기존 메모 첫 문장');
  assert.equal(f.starts.length, 4);
  assert.equal(f.controller.isRunning(), false);
  assert.match(f.messages.at(-1), /두 번 연속/);
});
test('given 한 문장 확정 후 when 2분 상한 then 뒤늦은 결과를 버린다', async () => {
  const f = fixture(), { promise } = await started(f);
  f.result(['받은 문장']); await tick(); f.timeout(120000); f.result(['추가 문장']); await promise;
  assert.deepEqual(f.writes, ['기존 메모 받은 문장']);
  assert.equal(f.controller.isRunning(), false);
});
test('given 첫 문장 확정 후 when 다음 문장이 2000자를 초과 then 앞 문장만 유지', async () => {
  const f = fixture(), { promise } = await started(f);
  f.result(['첫 문장']); await tick(); f.result(['가'.repeat(2000)]); await promise;
  assert.deepEqual(f.writes, ['기존 메모 첫 문장']);
  assert.equal(f.controller.isRunning(), false);
});

function streamingFixture(modeA = false) {
  let listener, checks = 0, permissions = 0, registrations = 0;
  const previews = [], traces = [];
  const f = fixture({
    available: async () => { checks++; return { available: true, codiStreaming: true, segmentedSession: true }; },
    checkPermissions: async () => { permissions++; return { speechRecognition: 'granted' }; },
    addListener: async (name, callback) => {
      assert.equal(name, 'codiSpeech'); registrations++; listener = callback;
      return { remove: async () => {} };
    }
  }, { segmented: () => modeA, preview: text => previews.push(text), trace: (...row) => traces.push(row) });
  return { ...f, previews, traces, counts: () => [checks, permissions, registrations],
    emit: (status, text) => listener({ status, session: f.starts.at(-1).session, matches: [text] }) };
}

test('given 중간 결과 when 첫 글자 표시 then 초안은 최종 결과만 세 문장 순서대로 보존', async () => {
  const f = streamingFixture(), { promise } = await started(f);
  f.emit('partial', '가상 초안');
  assert.deepEqual(f.writes, []); assert.equal(f.previews.at(-1), '가상 초안');
  for (const text of ['첫 문장', '둘째', '셋째']) { f.result([text]); await tick(); }
  assert.equal(f.value(), '기존 메모 첫 문장 둘째 셋째');
  assert.equal(f.starts[0].partialResults, true); assert.equal(f.starts[0].segmentedSession, false);
  assert.doesNotMatch(JSON.stringify(f.traces), /가상|둘째|셋째/);
  f.controller.cancel(); f.result([]); await promise;
});

test('given 한 번 준비된 화면 when 두 번째 탭 then 권한·가용성·리스너 각 한 번', async () => {
  const f = streamingFixture();
  for (let tap = 0; tap < 2; tap++) {
    const { promise } = await started(f);
    f.controller.cancel(); f.result([]); await promise;
  }
  assert.deepEqual(f.counts(), [1, 1, 1]);
  await f.controller.dispose();
});

test('given 재시작 시 busy와 no-match when 다음 문장 인식 then 실패 횟수 분리', async () => {
  const f = streamingFixture(), { promise } = await started(f);
  f.result(['첫째']); await tick();
  f.fail('RecognitionService busy'); await tick(); f.timeout(100); await tick();
  f.fail('No match'); await tick();
  f.result(['둘째']); await tick();
  assert.equal(f.value(), '기존 메모 첫째 둘째');
  f.controller.cancel(); f.result([]); await promise;
});

test('given A 모드 when 한 세션에서 세 구간 확정 then 재시작 없이 순서대로 보존', async () => {
  const f = streamingFixture(true), { promise } = await started(f);
  for (const text of ['가상 하나', '둘', '셋']) f.emit('segment', text);
  assert.equal(f.starts.length, 1); assert.equal(f.starts[0].segmentedSession, true);
  assert.equal(f.value(), '기존 메모 가상 하나 둘 셋');
  f.controller.cancel(); f.emit('segment', '늦은 결과'); f.result([]); await promise;
  assert.equal(f.writes.length, 3);
});
