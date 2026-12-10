const { test } = require('node:test');
const assert = require('node:assert/strict');
const { createVoiceInput, insertTranscript, fallback } = require('../../main/resources/static/js/codi_voice_input.js');

function fixture(overrides = {}, callbacks = {}) {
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
  const controller = createVoiceInput({ ...callbacks, plugin, maxLength: 10000, current: () => current,
    readDraft: () => ({ value, start: value.length, end: value.length }),
    writeDraft: text => { value = text; writes.push(text); }, state: s => history.push(s), message: s => messages.push(s),
    schedule: (callback, ms) => { timers.set(ms, callback); return ms; }, unschedule: id => timers.delete(id) });
  return { controller, history, messages, writes, starts, value: () => value, stops: () => stops, removed: () => removed,
    edit: text => { value = text; }, invalidate: () => { current = false; },
    result: matches => done({ matches }), fail: (error = 'not printed') => fail(new Error(error)), failWith: error => fail(error), event: status => listener({ status }), timeout: (ms = 30000) => timers.get(ms)() };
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
  assert.ok(f.history.includes('converting')); assert.equal(f.removed(), 1); assert.equal(f.stops(), 2);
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
  assert.deepEqual(f.writes, []); assert.equal(f.removed(), 1); assert.equal(f.stops(), 2);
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
  assert.deepEqual(f.messages, [fallback]); assert.equal(f.stops(), 2); assert.equal(f.removed(), 1);
});
test('given 응답 없는 인식 when 시간 초과 then 중단·기존 입력 보존', async () => {
  // given
  const f = fixture({}, { mode:"talk" }), { promise } = await started(f);
  // when
  f.timeout(); f.result(['늦은 결과']); await promise;
  // then
  assert.equal(f.stops(), 2); assert.deepEqual(f.writes, []); assert.match(f.messages[0], /시간이 끝났습니다/);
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
  f.result([]); await tick(); f.fail('No match'); await promise;
  assert.equal(f.value(), '기존 메모 첫 문장');
  assert.equal(f.starts.length, 4);
  assert.equal(f.controller.isRunning(), false);
  assert.match(f.messages.at(-1), /두 번 연속/);
});
test('given 전화 모드에서 한 문장 확정 후 when 2분 상한 then 뒤늦은 결과를 버린다', async () => {
  const f = fixture({}, {mode:'talk'}), { promise } = await started(f);
  f.result(['받은 문장']); await tick(); f.timeout(120000); f.result(['추가 문장']); await promise;
  assert.deepEqual(f.writes, ['기존 메모 받은 문장']);
  assert.equal(f.controller.isRunning(), false);
});
test('given 첫 문장 확정 후 when 다음 문장이 10000자를 초과 then 앞 문장만 유지', async () => {
  const f = fixture(), { promise } = await started(f);
  f.result(['첫 문장']); await tick(); f.result(['가'.repeat(10000)]); await promise;
  assert.deepEqual(f.writes, ['기존 메모 첫 문장']);
  assert.equal(f.controller.isRunning(), false);
});

test('given 긴 말의 첫 구간 when 전송 후 마지막 확정 결과 도착 then 끝 단어까지 보존', async () => {
  const f = fixture({finish:async () => {}}), {promise} = await started(f);
  f.result(['오늘 우리 학원 할 일']); await tick();
  f.event('started');
  const completed = f.controller.finish();
  f.result(['정리해 줘']);
  assert.equal(await completed,true);
  await promise;
  assert.equal(f.value(),'기존 메모 오늘 우리 학원 할 일 정리해 줘');
});

test('given WebView 중간 결과 when 브라우저 최종 결과 후 종료 then 마지막 단어 포함', async () => {
  const { browserPlugin } = require('../../main/resources/static/js/codi_voice_input.js');
  let recognizer;
  class Speech { start() { recognizer=this; } stop() { this.onend(); } }
  const plugin = browserPlugin(Speech), result = plugin.start();
  const part = (transcript,isFinal) => Object.assign([{transcript}], {isFinal});
  recognizer.onresult({resultIndex:0,results:[part('오늘 우리 학원 할 일',true),part('정리',false)]});
  recognizer.onresult({resultIndex:1,results:[part('오늘 우리 학원 할 일',true),part('정리해 줘',true)]});
  await plugin.finish();
  assert.deepEqual(await result,{matches:['오늘 우리 학원 할 일 정리해 줘']});
});

test('given partial 지원 APK when 오늘 뒤에 잠깐 멈추고 계속 말하면 then 최종 문장만 2.5초 뒤 확정', async()=>{
  const handlers={}, finalized=[], previews=[];
  const f=fixture({available:async()=>({available:true,partialWithFinal:true}),
    addListener:async(name,callback)=>{handlers[name]=callback;return {remove:()=>{}};}
  },{mode:'talk',onFinalized:x=>finalized.push(x),interim:x=>previews.push(x)});
  const {promise}=await started(f);
  assert.equal(f.starts[0].partialResults,true);assert.equal(f.starts[0].waitForFinal,true);
  handlers.partialResults({matches:['오늘']});
  assert.deepEqual(previews,['오늘']);assert.deepEqual(f.writes,[]);
  f.result(['오늘']); await tick();
  handlers.listeningState({status:'started'});
  f.result(['2학기 기말 직보 수업을 한다']);await tick();
  assert.deepEqual(finalized,[]);
  f.timeout(2500);f.result([]);await promise;
  assert.deepEqual(finalized,['기존 메모 오늘 2학기 기말 직보 수업을 한다']);
});

test('given 앞 어절 확정 when 네트워크 오류 then 기존 글만 남고 자동 전송용 결과 없음',async()=>{
  const finalized=[];let failures=0;
  const f=fixture({},{onFinalized:x=>finalized.push(x),onFailure:()=>failures++});
  const {promise}=await started(f);f.result(['오늘']);await tick();f.fail('Network error');await promise;
  assert.equal(f.value(),'기존 메모 오늘');assert.equal(failures,1);assert.deepEqual(finalized,[]);
});

test('given 받아쓰기에서 첫 구간 확정 when 다음 구간이 늦게 시작해도 then 두 구간을 이어 쓰고 수동 종료한다',async () => {
  const handlers = {}, finalized = [];
  const f = fixture({
    available:async () => ({available:true, partialWithFinal:true, readyEvents:true}),
    addListener:async (name,fn) => { handlers[name]=fn; return {remove(){}}; }
  },{onFinalized:text=>finalized.push(text)});
  const {promise}=await started(f);
  handlers.listeningState({status:'ready'});
  handlers.listeningState({status:'started'});
  handlers.listeningState({status:'stopped'});
  f.result(['오늘 가람중 2학년']); await tick();
  assert.equal(f.starts.length,2);
  handlers.listeningState({status:'ready'});
  assert.deepEqual(finalized,[]);
  f.result(['누리중 2학년 직보 수업']); await tick();
  assert.equal(f.controller.isRunning(),true);
  assert.equal(f.value(),'기존 메모 오늘 가람중 2학년 누리중 2학년 직보 수업');
  const ended = f.controller.finish();
  f.result([]);
  assert.equal(await ended,true);
  await promise;
});

test('given 전화 모드의 첫 구간 when 다음 인식기가 준비되기 전 then 재시작 대기를 침묵으로 세지 않는다',async () => {
  const handlers = {}, timers = new Map(), finalized=[];
  let resolve, draft='';
  const plugin={
    available:async()=>({available:true,readyEvents:true}),
    checkPermissions:async()=>({speechRecognition:'granted'}),
    addListener:async(name,fn)=>{handlers[name]=fn;return {remove(){}};},
    start:()=>new Promise(done=>{resolve=done;}), stop:()=>resolve?.({matches:[]})
  };
  const c=createVoiceInput({plugin,mode:'talk',maxLength:2000,current:()=>true,
    readDraft:()=>({value:draft,start:0,end:0}),writeDraft:v=>{draft=v;},
    onFinalized:text=>finalized.push(text),state(){},message(){},
    schedule:(fn,ms)=>{timers.set(ms,fn);return ms;},unschedule:id=>timers.delete(id)});
  const running=c.start(); await tick();
  resolve({matches:['오늘 가람중 2학년']}); await tick();
  assert.equal(timers.has(2500),false);
  handlers.listeningState({status:'ready'});
  assert.equal(timers.has(2500),true);
  handlers.listeningState({status:'started'}); assert.equal(timers.has(2500),false);
  resolve({matches:['누리중 2학년 직보 수업']}); await tick();
  handlers.listeningState({status:'ready'}); timers.get(2500)();
  await running;
  assert.deepEqual(finalized,['오늘 가람중 2학년 누리중 2학년 직보 수업']);
});

test('given 전화 모드 리스너 등록 중 취소 when 받아쓰기를 즉시 시작 then 이전 리스너와 마이크를 먼저 반납', async () => {
  const events = [];
  let registered, released, first = true;
  const plugin = {
    available: async () => ({ available: true, partialWithFinal: true }),
    checkPermissions: async () => ({ speechRecognition: 'granted' }),
    async addListener(name) {
      events.push('add ' + name);
      if (first) {
        first = false;
        await new Promise(resolve => { registered = resolve; });
      }
      return { remove: () => { events.push('remove ' + name); } };
    },
    async stop() {
      events.push('stop');
      if (events.includes('remove partialResults') && !released) {
        await new Promise(resolve => { released = resolve; });
      }
    },
    start: async () => { events.push('listen'); throw Error('Missing permission'); }
  };
  const options = { plugin, current: () => true, readDraft: () => ({value:''}), state() {}, message() {} };
  const talk = createVoiceInput({...options, mode:'talk'}), mic = createVoiceInput(options);
  const talking = talk.start(); await tick();
  talk.cancel();
  const dictating = mic.start(); await tick();
  assert.deepEqual(events, ['stop', 'add partialResults']);
  registered(); await tick();
  assert.deepEqual(events.slice(-2), ['remove partialResults', 'stop']);
  released(); await Promise.all([talking, dictating]);
  assert.deepEqual(events.slice(4), ['stop', 'add partialResults', 'add listeningState', 'listen',
    'remove partialResults', 'remove listeningState', 'stop']);
});

// 앱을 새로 연 뒤 첫 마이크: 인식 서비스가 차가워 마이크가 늦게 열리거나, 열리기 전에 오류로 끝난다.
function coldFixture(extra = {}) {
  const handlers = {};
  const f = fixture({
    available: async () => ({ available: true, partialWithFinal: true, readyEvents: true }),
    addListener: async (name, fn) => { handlers[name] = fn; return { remove() {} }; }, ...extra
  });
  const failCode = (message, code) => f.failWith(Object.assign(new Error(message), { code }));
  return { f, handlers, failCode };
}

test('given 첫 마이크 when Android가 아직 준비 전 then 「준비 중」이고 ready 뒤에만 「듣는 중」', async () => {
  // given
  const { f, handlers } = coldFixture();
  // when
  const { promise } = await started(f);
  // then
  assert.equal(f.history.at(-1), 'requesting');
  assert.ok(!f.history.includes('listening'));
  handlers.listeningState({ status: 'ready' });
  assert.equal(f.history.at(-1), 'listening');
  f.controller.cancel(); f.result([]); await promise;
});

test('given 첫 마이크 when 준비 전 오류(차가운 인식기) then 표준 인식기로 한 번 다시 시작해 받아쓴다', async () => {
  // given
  const { f, handlers, failCode } = coldFixture();
  const { promise } = await started(f);
  // when
  failCode('error from server', 'SPEECH_BEFORE_READY_11'); await tick();
  // then
  assert.equal(f.starts.length, 2);
  assert.equal(f.starts[0].preferOnDevice, undefined);
  assert.equal(f.starts[1].preferOnDevice, false);
  assert.deepEqual(f.messages, []);
  handlers.listeningState({ status: 'ready' });
  f.result(['내일 보강 안내']); await tick();
  assert.equal(f.value(), '기존 메모 내일 보강 안내');
  f.controller.cancel(); f.result([]); await promise;
});

test('given 표준 인식기로 바꾼 뒤 when 또 준비 전 오류 then 더 바꾸지 않고 기존 실패 처리로 끝난다', async () => {
  const { f, failCode } = coldFixture();
  const { promise } = await started(f);
  failCode('error from server', 'SPEECH_BEFORE_READY_11'); await tick();
  failCode('error from server', 'SPEECH_BEFORE_READY_11'); await tick();
  failCode('error from server', 'SPEECH_BEFORE_READY_11'); await tick();
  await promise;
  assert.ok(f.starts.slice(1).every(options => options.preferOnDevice === false));
  assert.ok(f.starts.length <= 3);
  assert.equal(f.controller.isRunning(), false);
  assert.deepEqual(f.messages, [fallback]);
});

test('given 준비된 뒤 when 오류 then 인식기를 바꾸지 않는다(침묵·실패는 기존 규칙)', async () => {
  const { f, handlers, failCode } = coldFixture();
  const { promise } = await started(f);
  handlers.listeningState({ status: 'ready' });
  failCode('No speech input', 'SPEECH_6'); await tick();
  f.timeout(300); await tick(); // 조용한 마이크는 잠깐 쉬고 같은 인식기로 다시 듣는다
  assert.equal(f.starts.length, 2);
  assert.ok(f.starts.every(options => options.preferOnDevice === undefined));
  f.controller.cancel(); f.result([]); await promise;
});

test('given 이번만 허용 권한 when 권한 창이 떠 있는 동안 then 화면 숨김으로 취소하지 않도록 대기 중임을 알린다', async () => {
  // given
  let grant;
  const f = fixture({ checkPermissions: async () => ({ speechRecognition: 'prompt' }),
    requestPermissions: () => new Promise(resolve => { grant = resolve; }) });
  // when
  const { promise } = await started(f);
  // then
  assert.equal(f.controller.awaitingPermission(), true);
  grant({ speechRecognition: 'granted' }); await tick(); await tick();
  assert.equal(f.controller.awaitingPermission(), false);
  assert.equal(f.starts.length, 1);
  f.controller.cancel(); f.result([]); await promise;
});

// ── Android CodiDictation: one native session per tap ─────────────────────────
const { createNativeDictation } = require('../../main/resources/static/js/codi_voice_input.js');

function nativeFixture(overrides = {}, initial = '기존 메모') {
  let value = initial, current = true;
  const listeners = new Map(), timers = new Map();
  const history = [], messages = [], writes = [], calls = [];
  const plugin = {
    available: async () => ({ available: true }),
    checkPermissions: async () => ({ microphone: 'granted' }),
    requestPermissions: async () => { calls.push('requestPermissions'); return { microphone: 'granted' }; },
    addListener: async (name, callback) => { listeners.set(name, callback); return { remove: async () => { calls.push('remove:' + name); listeners.delete(name); } }; },
    removeAllListeners: async () => { calls.push('removeAll'); },
    start: async options => { calls.push('start:' + options.language); },
    finish: async () => { calls.push('finish'); },
    stop: async () => { calls.push('stop'); }, ...overrides
  };
  const controller = createNativeDictation({ plugin, maxLength: 30, current: () => current,
    readDraft: () => ({ value, start: value.length, end: value.length }),
    writeDraft: text => { value = text; writes.push(text); }, state: s => history.push(s), message: s => messages.push(s),
    schedule: (callback, ms) => { timers.set(ms, callback); return ms; }, unschedule: id => timers.delete(id) });
  return { controller, history, messages, writes, calls, plugin, value: () => value, edit: text => { value = text; },
    emit: (name, event) => listeners.get(name)?.(event), listening: () => listeners.size, timeout: ms => timers.get(ms)() };
}

test('given 네이티브 받아쓰기 when 준비 후 듣기 then 준비 중 → 듣는 중 순서로 표시', async () => {
  // given
  const f = nativeFixture();
  // when
  await f.controller.start();
  f.emit('state', { state: 'preparing' });
  f.emit('state', { state: 'listening' });
  // then
  assert.deepEqual(f.history, ['requesting', 'requesting', 'listening']);
  assert.deepEqual(f.calls, ['stop', 'removeAll', 'start:ko-KR']);
  assert.equal(f.controller.isRunning(), true);
});
test('given 듣는 중 when 문장이 여러 번 도착 then 같은 세션에서 모두 이어 붙이고 전송하지 않음', async () => {
  // given
  const f = nativeFixture();
  await f.controller.start(); f.emit('state', { state: 'listening' });
  // when
  f.emit('text', { text: '민수 결석' }); f.emit('text', { text: '  ' }); f.emit('text', { text: '내일 보강' });
  // then
  assert.deepEqual(f.writes, ['기존 메모 민수 결석', '기존 메모 민수 결석 내일 보강']);
  assert.equal(f.calls.filter(c => c.startsWith('start')).length, 1);
  assert.equal(f.controller.isRunning(), true);
});
test('given 받아쓴 문장 when 마이크 재탭(finish) then 네이티브 finish 후 stopped(user)에서 true로 종료', async () => {
  // given
  const f = nativeFixture();
  await f.controller.start(); f.emit('text', { text: '확인' });
  // when
  const finished = f.controller.finish();
  f.emit('state', { state: 'stopped', reason: 'user' });
  // then
  assert.equal(await finished, true);
  assert.ok(f.calls.includes('finish'));
  assert.equal(f.controller.isRunning(), false);
  assert.equal(f.history.at(-1), 'idle');
  assert.deepEqual(f.messages, ['받아쓴 내용을 확인해 주세요.']);
});
test('given 듣는 중 when 말이 없어 stopped(silence) then 안내·입력 보존·리스너 제거', async () => {
  // given
  const f = nativeFixture();
  await f.controller.start(); f.emit('text', { text: '숙제' });
  // when
  f.emit('state', { state: 'stopped', reason: 'silence' }); await tick();
  // then
  assert.equal(f.value(), '기존 메모 숙제');
  assert.match(f.messages[0], /말이 없어/);
  assert.ok(f.calls.includes('remove:text') && f.calls.includes('remove:state'));
  assert.equal(f.calls.filter(c => c === 'stop').length, 1); // only the pre-start release
});
test('given 듣는 중 when 사용자가 직접 수정 후 문장 도착 then 원문 보존·네이티브 중지', async () => {
  // given
  const f = nativeFixture();
  await f.controller.start();
  // when
  f.edit('직접 고친 글'); f.emit('text', { text: '음성 결과' }); await tick();
  // then
  assert.equal(f.value(), '직접 고친 글'); assert.deepEqual(f.writes, []);
  assert.match(f.messages[0], /입력 내용이 바뀌어/);
  assert.equal(f.calls.filter(c => c === 'stop').length, 2);
});
test('given 취소 when 늦은 문장 then 입력 변경 없음', async () => {
  // given
  const f = nativeFixture();
  await f.controller.start();
  // when
  f.controller.cancel(); f.emit('text', { text: '늦은 결과' }); await tick();
  // then
  assert.deepEqual(f.writes, []); assert.equal(f.controller.isRunning(), false);
});
test('given 최대 길이 when 넘치는 문장 then 넣지 않고 안내 후 중지', async () => {
  // given
  const f = nativeFixture({}, '');
  await f.controller.start(); f.emit('text', { text: '가'.repeat(20) });
  // when
  f.emit('text', { text: '나'.repeat(20) }); await tick();
  // then
  assert.deepEqual(f.writes, ['가'.repeat(20)]); assert.match(f.messages[0], /30자까지 입력할 수 있습니다/);
  assert.equal(f.controller.isRunning(), false);
});
test('given 권한 미허용 when 시작 then 마이크 권한을 한 번 요청하고 거절이면 안내', async () => {
  // given
  const f = nativeFixture({ checkPermissions: async () => ({ microphone: 'prompt' }), requestPermissions: async () => ({ microphone: 'denied' }) });
  // when
  await f.controller.start();
  // then
  assert.deepEqual(f.messages, ['설정 → 앱 → 코디 → 권한에서 마이크를 허용해 주세요']);
  assert.ok(!f.calls.some(c => c.startsWith('start'))); assert.equal(f.controller.isRunning(), false);
});
test('given 네이티브 오류 when stopped(error) then 일반 안내만 노출', async () => {
  // given
  const f = nativeFixture();
  await f.controller.start();
  // when
  f.emit('state', { state: 'stopped', reason: 'error:2' });
  // then
  assert.deepEqual(f.messages, [fallback]); assert.equal(f.controller.isRunning(), false);
});
test('given 시작 거절 when Missing permission then 권한 안내', async () => {
  // given
  const f = nativeFixture({ start: async () => { throw new Error('Missing permission'); } });
  // when
  await f.controller.start();
  // then
  assert.deepEqual(f.messages, ['설정 → 앱 → 코디 → 권한에서 마이크를 허용해 주세요']); assert.equal(f.controller.isRunning(), false);
});
test('given finish 응답 없음 when 5초 then 안내 후 네이티브 중지', async () => {
  // given
  const f = nativeFixture();
  await f.controller.start();
  // when
  const finished = f.controller.finish(); f.timeout(5000);
  // then
  assert.equal(await finished, false); assert.match(f.messages[0], /마지막 말을 확인하지 못했습니다/);
  await tick(); assert.equal(f.calls.filter(c => c === 'stop').length, 2);
});
